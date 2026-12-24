package com.streamline.cinema.ui.player

import androidx.media3.common.Player
import kotlin.math.abs

// Providers that accept the tune and then stall the manifest never emit a
// player error (the retry policy keeps backing off), so a live tune needs its
// own deadline before the UI is allowed to keep spinning.
internal const val LIVE_TUNE_WATCHDOG_MS = 20_000L
// A film has a bounded manifest/segment chain, but a slow CDN can still answer
// the first request and then dribble nothing. The deadline is generous enough
// for a cold TLS + manifest chain and short enough to surface the failure panel
// before the user gives up on the spinner.
internal const val VOD_TUNE_WATCHDOG_MS = 35_000L
// VLC/mpv discover every rendition of a master playlist through the loopback
// proxy before the first frame, which takes far longer than ExoPlayer's tune.
internal const val NATIVE_TUNE_WATCHDOG_MS = 60_000L
// A live native tune still needs to fit the live stall budget: a stalled
// VLC/mpv channel retries near 30 s, not after the full film window.
internal const val NATIVE_LIVE_TUNE_WATCHDOG_MS = 30_000L
// The same applies mid-stream: a cut connection keeps the loader retrying well
// past a minute, so watch the playhead instead of waiting for Media3 to give up.
internal const val PLAYBACK_STALL_WATCHDOG_MS = 15_000L
internal const val PLAYBACK_STALL_POLL_MS = 1_000L
internal const val PLAYBACK_MIN_PROGRESS_MS = 250L
// A BUFFERING player is not a frozen one: the proxy allows a 20 s segment read
// (plus one connection-stage retry), Media3's adaptive reads get 30 s and
// progressive reads 45 s, so a stall reload before those deadlines expire
// throws away a fill that was about to complete. Buffering therefore counts as
// progress for as long as a native tune itself is allowed to take; a loader
// that never leaves BUFFERING still surfaces the panel after this window.
internal const val BUFFERING_PROGRESS_GRACE_MS = 60_000L
// A live channel has no playhead to keep, so a stuck refill should be retried
// sooner than a film's. Thirty seconds still covers the proxy's 20 s segment
// read plus one retry, so a fill that is about to complete is not cut short.
internal const val LIVE_BUFFERING_PROGRESS_GRACE_MS = 30_000L

/** The buffering grace for a stream: shorter for live, longer for a film. */
internal fun bufferingProgressGraceMs(isLive: Boolean): Long =
    if (isLive) LIVE_BUFFERING_PROGRESS_GRACE_MS else BUFFERING_PROGRESS_GRACE_MS

/** Tune deadline for one attempt, including the native engines' extra work. */
internal fun tuneWatchdogMs(isLive: Boolean, nativeEngine: Boolean): Long = when {
    nativeEngine && isLive -> NATIVE_LIVE_TUNE_WATCHDOG_MS
    nativeEngine -> NATIVE_TUNE_WATCHDOG_MS
    isLive -> LIVE_TUNE_WATCHDOG_MS
    else -> VOD_TUNE_WATCHDOG_MS
}

// A stall is first retried in place, because most are the provider recycling a
// session rather than a dead source. Live reconnects are cheap (no resume
// point), a film spends fewer attempts because each one costs another window.
internal const val LIVE_STALL_RETRY_LIMIT = 3
internal const val VOD_STALL_RETRY_LIMIT = 2
// Error-path reconnects share the budget: live retries outlast a film's
// because there is no playhead to lose when a channel is re-tuned.
internal const val LIVE_ERROR_RETRY_LIMIT = 3
internal const val VOD_ERROR_RETRY_LIMIT = 2
// A playhead that slid out of the live window is re-prepared straight back to
// the edge. It is not charged to the reconnect budget above, because on a
// short window it can happen several times before a genuinely dead edge does.
internal const val LIVE_EDGE_RECOVERY_LIMIT = 6
// Provider session/rate limits clear on the provider's clock, not ours. A
// channel waits longer because zapping back is free; a film stops after two
// waits so a genuinely expired link still reaches the panel (and failover).
internal const val LIVE_PROVIDER_RETRY_LIMIT = 4
internal const val VOD_PROVIDER_RETRY_LIMIT = 2

/**
 * The slice of [Player] the watchdogs observe. Keeping it this narrow lets
 * unit tests drive both state machines with a fake instead of a real player.
 */
internal interface WatchdogPlayer {
    val playbackState: Int
    val hasError: Boolean
    val playWhenReady: Boolean
    val suppressionReason: Int
    val currentPosition: Long
    val bufferedPosition: Long
}

internal enum class TuneDecision {
    /** Keep polling; the stream is still within its deadline. */
    Continue,

    /** The tune succeeded. */
    Ready,

    /** A player/native failure already owns the screen. */
    Aborted,

    /** Deadline hit with another route still untried: retry through the proxy. */
    TryProxy,

    /** Deadline hit with nothing left to try: surface the stall panel. */
    Failed
}

/**
 * Hard deadline for a live tune. A provider that accepts the connection and
 * then sends no manifest produces no error code, so Media3 would buffer
 * indefinitely; after [deadlineMs] the player is stopped and either retried
 * once through the proxy (when a direct attempt may run out of time on a
 * UA-gated origin), or reported as stalled.
 */
internal class TuneWatchdog(
    private val startedAtMs: Long,
    private val deadlineMs: Long = LIVE_TUNE_WATCHDOG_MS
) {
    fun tick(
        player: WatchdogPlayer,
        nowMs: Long,
        nativeError: Boolean,
        canTryProxy: Boolean,
        isHls: Boolean
    ): TuneDecision = when {
        player.playbackState == Player.STATE_READY -> TuneDecision.Ready
        player.hasError || nativeError -> TuneDecision.Aborted
        nowMs - startedAtMs < deadlineMs -> TuneDecision.Continue
        canTryProxy && isHls -> TuneDecision.TryProxy
        else -> TuneDecision.Failed
    }
}

internal enum class StallDecision {
    /** Not armed yet, paused, scrubbing, or audio suppressed. */
    Idle,

    /** The playhead moved (or the first sample was taken). */
    Progress,

    /** Armed and playing, but the playhead has not moved for the stall window. */
    Stalled,

    /** Playback finished. */
    Ended
}

/**
 * Mid-stream liveness check: once the stream has reached READY, watch the
 * playhead rather than the buffering state. A frozen loader keeps Media3
 * retrying for over a minute; [stallMs] catches it while still ignoring user
 * pauses, scrubs and audio-focus suppression, which reset the window.
 *
 * A seek parks the playhead while the player refills from the new position, so
 * buffer growth counts as progress too. Progress is accumulated against
 * anchors for both values, not a per-poll delta: a provider that trickles in
 * less than [minProgressMs] per poll still moves the anchor over time, so a
 * slow-but-alive stream never trips the panel while a fully frozen one never
 * accumulates the window. A jump in either direction larger than
 * [minProgressMs] is a seek and re-baselines the anchors.
 *
 * Engines without a forward-buffer reading (VLC/MPV report the playhead as the
 * buffered position) are judged by their buffering state instead, and so is
 * every other engine: a refill is bounded by [bufferingGraceMs], which is what
 * the transports above are already allowed to spend before giving up.
 */
internal class StallWatchdog(
    private val stallMs: Long = PLAYBACK_STALL_WATCHDOG_MS,
    private val minProgressMs: Long = PLAYBACK_MIN_PROGRESS_MS,
    private val bufferingGraceMs: Long = BUFFERING_PROGRESS_GRACE_MS
) {
    private var armed = false
    private var anchorPosition = Long.MIN_VALUE
    private var anchorBuffered = Long.MIN_VALUE
    private var lastProgressAt = Long.MIN_VALUE
    private var bufferingSince = Long.MIN_VALUE

    fun tick(player: WatchdogPlayer, nowMs: Long, scrubbing: Boolean): StallDecision {
        when (player.playbackState) {
            Player.STATE_ENDED -> return StallDecision.Ended
            Player.STATE_READY -> armed = true
        }
        if (!armed) return StallDecision.Idle
        if (lastProgressAt == Long.MIN_VALUE) lastProgressAt = nowMs
        val tracking = player.playWhenReady &&
            player.playbackState != Player.STATE_IDLE &&
            player.suppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
            !scrubbing
        if (!tracking) {
            reset(nowMs)
            bufferingSince = Long.MIN_VALUE
            return StallDecision.Idle
        }
        val position = player.currentPosition
        val buffered = player.bufferedPosition
        val positionMoved = anchorPosition == Long.MIN_VALUE ||
            abs(position - anchorPosition) >= minProgressMs
        val bufferedMoved = anchorBuffered == Long.MIN_VALUE ||
            abs(buffered - anchorBuffered) >= minProgressMs
        // A READY player must advance its playhead to count as alive. Loader
        // growth while presentation is frozen (decoder stall, audio underrun)
        // used to reset the stall timer, hiding a frozen picture behind a full
        // buffer. Buffer growth is progress only while the player is refilling.
        val moved = if (player.playbackState == Player.STATE_READY) {
            positionMoved
        } else {
            positionMoved || bufferedMoved
        }
        if (moved) {
            anchorPosition = position
            anchorBuffered = buffered
            lastProgressAt = nowMs
            bufferingSince = Long.MIN_VALUE
            return StallDecision.Progress
        }
        // A refill freezes the playhead (and, for the native engines, the
        // buffered reading too). The transports below it are allowed 20-45 s
        // per read plus retries, so a buffering player is only declared dead
        // after that grace; the 15 s window applies to a READY player whose
        // pipeline itself has stopped.
        if (player.playbackState == Player.STATE_BUFFERING) {
            if (bufferingSince == Long.MIN_VALUE) bufferingSince = nowMs
            if (nowMs - bufferingSince >= bufferingGraceMs) return StallDecision.Stalled
            // Once the refill ends, the READY freeze window starts from here
            // rather than from the last byte that arrived.
            lastProgressAt = nowMs
            return StallDecision.Idle
        }
        // A READY tick ends the refill; a later one gets a fresh grace.
        bufferingSince = Long.MIN_VALUE
        return if (nowMs - lastProgressAt >= stallMs) StallDecision.Stalled else StallDecision.Idle
    }

    private fun reset(nowMs: Long) {
        anchorPosition = Long.MIN_VALUE
        anchorBuffered = Long.MIN_VALUE
        lastProgressAt = nowMs
    }
}

/**
 * Budget for retrying the same source before the error panel (and its source
 * failover) owns the stream. Live reconnects are cheap because a re-tune has
 * no resume point; a film spends fewer attempts because each one costs a full
 * stall window.
 */
internal fun errorRetryLimit(isLive: Boolean): Int =
    if (isLive) LIVE_ERROR_RETRY_LIMIT else VOD_ERROR_RETRY_LIMIT

internal fun stallRetryLimit(isLive: Boolean): Int =
    if (isLive) LIVE_STALL_RETRY_LIMIT else VOD_STALL_RETRY_LIMIT

internal fun providerRetryLimit(isLive: Boolean): Int =
    if (isLive) LIVE_PROVIDER_RETRY_LIMIT else VOD_PROVIDER_RETRY_LIMIT

// Flussonic remembers a denied token for two minutes, so each retry stays well
// clear of that window; retrying every few seconds only keeps the ban fresh.
internal fun providerRetryDelayMs(attempt: Int): Long = when (attempt) {
    1 -> 20_000L
    2 -> 45_000L
    3 -> 90_000L
    else -> 120_000L
}

// A stalled player is usually stopped first, so its retry only has to serialize
// a new request; transient errors keep a short backoff to let the provider
// recover. A live retry re-prepares the same player at the live edge instead,
// so it costs no start gate and can begin sooner. The stall watchdog already
// waited its full window before this delay, so the provider has had time to
// recover.
internal fun stallRetryDelayMs(attempt: Int, isLive: Boolean = false): Long =
    if (isLive) minOf(1_000L * attempt, 5_000L) else minOf(2_000L * attempt, 8_000L)

internal fun transientReconnectDelayMs(attempt: Int, isLive: Boolean): Long =
    if (isLive) minOf(5_000L * attempt, 15_000L) else minOf(3_000L * attempt, 10_000L)
