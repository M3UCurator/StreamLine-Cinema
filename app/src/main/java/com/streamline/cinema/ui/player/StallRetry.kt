package com.streamline.cinema.ui.player

/** A paused position at or below this is not worth a resume seek on retry. */
internal const val STALL_RESUME_MIN_MS = 5_000L

/** How one stall retry treats the player. */
internal enum class StallRetryMode {
    /** Live (Media3): keep the player and its buffer, and re-prepare at the live edge. */
    LIVE_EDGE_IN_PLACE,

    /** Live (native engines): stop and rebuild the load so VLC/mpv reopen the stream. */
    LIVE_RELOAD,

    /** VOD: stop, reload, then seek back to the saved playhead when there is one. */
    STOP_AND_RESUME
}

/**
 * What a stall retry does once its backoff elapses.
 *
 * [resumePositionMs] is the saved playhead for a VOD retry, or null when the
 * position is too early to matter or the retry uses the live edge.
 */
internal data class StallRetryPlan(
    val mode: StallRetryMode,
    val resumePositionMs: Long?
)

/**
 * The stall retry choice. A live channel has no playhead to keep, so the
 * player is not stopped: it keeps its instance and buffer and re-prepares in
 * place at the live edge. A film stops and reloads, and returns to the saved
 * playhead only when that spot is more than [STALL_RESUME_MIN_MS] in.
 *
 * VLC/mpv cannot re-prepare a prepared engine in place, so a live native stall
 * uses a full reload instead of the Media3 edge seek.
 *
 * Pure, so both choices are tested without a device.
 */
internal fun stallRetryPlan(
    isLive: Boolean,
    positionMs: Long,
    isNativeEngine: Boolean = false
): StallRetryPlan = when {
    isLive && !isNativeEngine ->
        StallRetryPlan(StallRetryMode.LIVE_EDGE_IN_PLACE, resumePositionMs = null)
    isLive -> StallRetryPlan(StallRetryMode.LIVE_RELOAD, resumePositionMs = null)
    else ->
        StallRetryPlan(
            StallRetryMode.STOP_AND_RESUME,
            resumePositionMs = positionMs.takeIf { it > STALL_RESUME_MIN_MS }
        )
    }
