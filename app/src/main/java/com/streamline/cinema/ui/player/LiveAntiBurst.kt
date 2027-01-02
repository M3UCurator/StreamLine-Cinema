package com.streamline.cinema.ui.player

import android.util.Log
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.AnalyticsListener

/**
 * Live anti-burst policy.
 *
 * Live IPTV lines deliver segments in irregular bursts: one fast delivery is
 * followed by a slower one. The player drains its forward buffer during the
 * slow part, and once the buffer is gone the picture stutters for a fraction of
 * a second ("micro-stutter") without a full rebuffer.
 *
 * The live window keeps a deep cushion ([LIVE_ANTI_BURST_MAX_BUFFER_MS]) and
 * this monitor watches segment delivery:
 *  - A delivery spike followed by a sharp throughput drop, a low forward
 *    buffer or a rebuffer counts as a burst symptom.
 *  - On a symptom the monitor lowers the video bitrate ceiling to a safe share
 *    of the slowest measured rate, so ABR picks a rendition the line can keep
 *    up with.
 *  - After the buffer has stayed healthy for a hold time, the ceiling climbs
 *    back in small steps until the monitor is uncapped again.
 *
 * The logic is pure, so a unit test can feed fixed timestamps and bitrates.
 */
internal const val LIVE_ANTI_BURST_MAX_BUFFER_MS = 60_000
internal const val LIVE_ANTI_BURST_SAMPLE_MS = 1_000L
internal const val LIVE_ANTI_BURST_LOW_BUFFER_MS = 10_000L
internal const val LIVE_ANTI_BURST_HEALTHY_BUFFER_MS = 30_000L
internal const val LIVE_ANTI_BURST_SPIKE_RATIO = 1.8
internal const val LIVE_ANTI_BURST_DROP_RATIO = 0.6
internal const val LIVE_ANTI_BURST_SPIKE_WINDOW_MS = 8_000L
internal const val LIVE_ANTI_BURST_HEADROOM = 0.60
internal const val LIVE_ANTI_BURST_REDUCE_COOLDOWN_MS = 2_000L
internal const val LIVE_ANTI_BURST_RECOVERY_HOLD_MS = 20_000L
internal const val LIVE_ANTI_BURST_RECOVERY_STEP_MS = 12_000L
internal const val LIVE_ANTI_BURST_RECOVERY_FACTOR = 1.25
internal const val LIVE_ANTI_BURST_MIN_BITRATE_BPS = 400_000L
internal const val LIVE_ANTI_BURST_SAMPLE_COUNT = 7
internal const val LIVE_ANTI_BURST_STARTUP_GRACE_MS = 15_000L
internal const val LIVE_ANTI_BURST_SEEK_GRACE_MS = 10_000L

/**
 * Buffer thresholds scaled to the planned live window. A low-RAM box plans a
 * 15-60 s request down to the seconds its 16/24 MiB byte budget holds (about
 * 6.7 s at the 20 Mbps reference), so the fixed 6 s / 20 s thresholds would
 * lower the cap on every poll and never see a healthy buffer.
 */
internal fun liveAntiBurstLowBufferMs(plannedMaxBufferMs: Int): Long =
    minOf(LIVE_ANTI_BURST_LOW_BUFFER_MS, (plannedMaxBufferMs / 4).toLong().coerceAtLeast(1_000L))

internal fun liveAntiBurstHealthyBufferMs(plannedMaxBufferMs: Int): Long =
    minOf(
        LIVE_ANTI_BURST_HEALTHY_BUFFER_MS,
        (plannedMaxBufferMs / 2).toLong().coerceAtLeast(liveAntiBurstLowBufferMs(plannedMaxBufferMs))
    )

internal enum class LiveAntiBurstAction {
    /** Nothing changed: the line looks stable. */
    NONE,

    /** A burst symptom lowered the video bitrate ceiling. */
    REDUCE,

    /** The buffer is healthy again and the ceiling climbed one step. */
    RECOVER
}

internal data class LiveAntiBurstDecision(
    val capBps: Int,
    val action: LiveAntiBurstAction,
    val burstDetected: Boolean,
    val reason: String
)

/**
 * Monitors live throughput and buffer level and decides the video bitrate
 * ceiling. The baseline is the median of the last [LIVE_ANTI_BURST_SAMPLE_COUNT]
 * throughput samples, so one delivery spike neither hides a drop nor raises
 * the safe rate on its own.
 */
internal class LiveAntiBurstMonitor(
    private val lowBufferMs: Long = LIVE_ANTI_BURST_LOW_BUFFER_MS,
    private val healthyBufferMs: Long = LIVE_ANTI_BURST_HEALTHY_BUFFER_MS
) {
    private val samples = ArrayDeque<Long>()
    private var capBps = UNCAPPED_BPS
    private var lastThroughputBps = 0L
    private var lastSpikeAtMs = Long.MIN_VALUE
    private var lastSymptomAtMs = Long.MIN_VALUE
    private var lastAdjustAtMs = Long.MIN_VALUE
    private var firstBufferAtMs = Long.MIN_VALUE
    private var bufferArmed = false

    /** Current ceiling handed to the track selector; [Int.MAX_VALUE] means uncapped. */
    val currentCapBps: Int
        get() = if (capBps >= UNCAPPED_BPS) Int.MAX_VALUE else capBps.toInt()

    /** Feeds one segment load. [throughputBps] is the burst-sensitive sample. */
    fun onThroughput(nowMs: Long, throughputBps: Long): LiveAntiBurstDecision {
        if (throughputBps <= 0L) return stable()
        val sample = throughputBps
        val baseline = medianSample()
        val previous = lastThroughputBps
        samples.addLast(sample)
        while (samples.size > LIVE_ANTI_BURST_SAMPLE_COUNT) samples.removeFirst()
        lastThroughputBps = sample

        if (baseline > 0L &&
            sample >= (baseline * LIVE_ANTI_BURST_SPIKE_RATIO).toLong()
        ) {
            lastSpikeAtMs = nowMs
        }
        val afterRecentSpike = lastSpikeAtMs != Long.MIN_VALUE &&
            nowMs >= lastSpikeAtMs &&
            nowMs - lastSpikeAtMs <= LIVE_ANTI_BURST_SPIKE_WINDOW_MS
        val droppedAfterSpike = baseline > 0L && afterRecentSpike && (
            sample <= (baseline * LIVE_ANTI_BURST_DROP_RATIO).toLong() ||
                (previous > 0L && sample <= (previous * LIVE_ANTI_BURST_DROP_RATIO).toLong())
            )
        if (droppedAfterSpike) {
            // One spike-and-drop pair is one burst; consume the spike so the
            // following low samples do not step down again on every load.
            lastSpikeAtMs = Long.MIN_VALUE
            return reduce(nowMs, sample, burst = true, reason = "throughput dropped after a burst")
        }
        return stable()
    }

    /** Feeds the forward buffer level, polled while live playback runs. */
    fun onBufferLevel(nowMs: Long, bufferMs: Long): LiveAntiBurstDecision {
        val level = bufferMs.coerceAtLeast(0L)
        if (firstBufferAtMs == Long.MIN_VALUE) firstBufferAtMs = nowMs
        if (level >= healthyBufferMs) {
            bufferArmed = true
            return recover(nowMs)
        }
        // During the live open the buffer starts at the 1.5 s start gate and
        // climbs to the deep window. That fill is not a burst symptom, so the
        // low-buffer cut waits for a healthy level or the startup grace time.
        val armed = bufferArmed || nowMs - firstBufferAtMs >= LIVE_ANTI_BURST_STARTUP_GRACE_MS
        if (level < lowBufferMs && armed) {
            return reduce(
                nowMs,
                lastThroughputBps,
                burst = false,
                reason = "live buffer low ($level ms)"
            )
        }
        return stable()
    }

    /** A live rebuffer is the strongest burst symptom: lower the ceiling now. */
    fun onRebuffer(nowMs: Long): LiveAntiBurstDecision =
        reduce(nowMs, lastThroughputBps, burst = false, reason = "live rebuffer")

    private fun reduce(
        nowMs: Long,
        sampleBps: Long,
        burst: Boolean,
        reason: String
    ): LiveAntiBurstDecision {
        // The symptom clock always moves so a later recovery waits a full hold
        // after the last problem, even when the cooldown blocks another step.
        lastSymptomAtMs = nowMs
        if (lastAdjustAtMs != Long.MIN_VALUE &&
            nowMs - lastAdjustAtMs < LIVE_ANTI_BURST_REDUCE_COOLDOWN_MS
        ) {
            return decision(LiveAntiBurstAction.NONE, burst, reason)
        }
        val reference = listOf(medianSample(), sampleBps)
            .filter { it > 0L }
            .minOrNull() ?: return decision(LiveAntiBurstAction.NONE, burst, reason)
        val target = (reference * LIVE_ANTI_BURST_HEADROOM).toLong()
            .coerceAtLeast(LIVE_ANTI_BURST_MIN_BITRATE_BPS)
        if (target >= capBps) {
            return decision(LiveAntiBurstAction.NONE, burst, reason)
        }
        capBps = target
        lastAdjustAtMs = nowMs
        lastSpikeAtMs = Long.MIN_VALUE
        return decision(LiveAntiBurstAction.REDUCE, burst, reason)
    }

    private fun recover(nowMs: Long): LiveAntiBurstDecision {
        if (capBps >= UNCAPPED_BPS) return stable()
        if (lastSymptomAtMs == Long.MIN_VALUE ||
            nowMs - lastSymptomAtMs < LIVE_ANTI_BURST_RECOVERY_HOLD_MS
        ) {
            return stable()
        }
        if (lastAdjustAtMs != Long.MIN_VALUE &&
            nowMs - lastAdjustAtMs < LIVE_ANTI_BURST_RECOVERY_STEP_MS
        ) {
            return stable()
        }
        val grown = (capBps * LIVE_ANTI_BURST_RECOVERY_FACTOR).toLong()
            .coerceAtMost(UNCAPPED_BPS)
        if (grown <= capBps) return stable()
        capBps = grown
        lastAdjustAtMs = nowMs
        return decision(LiveAntiBurstAction.RECOVER, false, "live buffer healthy")
    }

    private fun medianSample(): Long {
        if (samples.isEmpty()) return 0L
        val sorted = samples.sorted()
        return sorted[sorted.size / 2]
    }

    private fun stable(): LiveAntiBurstDecision =
        decision(LiveAntiBurstAction.NONE, false, "stable")

    private fun decision(
        action: LiveAntiBurstAction,
        burst: Boolean,
        reason: String
    ): LiveAntiBurstDecision = LiveAntiBurstDecision(
        capBps = currentCapBps,
        action = action,
        burstDetected = burst,
        reason = reason
    )

    private companion object {
        // The same value the video ceiling uses for "no cap".
        val UNCAPPED_BPS = Int.MAX_VALUE.toLong()
    }
}

/**
 * Feeds the [LiveAntiBurstMonitor] from Media3's own load samples. Every segment
 * load reports bytes and load time, so the instantaneous delivery rate is the
 * burst-sensitive input; a smoothed estimate is the fallback. The probe exposes
 * the current ceiling so the player re-applies its video ceiling without a
 * rebuild.
 */
@OptIn(UnstableApi::class)
internal class LiveAntiBurstProbe(
    private val monitor: LiveAntiBurstMonitor
) : AnalyticsListener {
    @Volatile var rateCapBps: Int = monitor.currentCapBps
        private set
    private var reachedReady = false
    private var seekQuietUntilMs = Long.MIN_VALUE

    /** A user seek or Jump to live can refill the buffer without a real burst. */
    fun onUserSeek(nowMs: Long) {
        seekQuietUntilMs = nowMs + LIVE_ANTI_BURST_SEEK_GRACE_MS
    }

    private fun seekQuiet(nowMs: Long): Boolean = nowMs < seekQuietUntilMs

    override fun onPlaybackStateChanged(
        eventTime: AnalyticsListener.EventTime,
        playbackState: Int
    ) = onPlaybackState(eventTime.realtimeMs, playbackState)

    override fun onBandwidthEstimate(
        eventTime: AnalyticsListener.EventTime,
        totalLoadTimeMs: Int,
        totalBytesLoaded: Long,
        bitrateEstimate: Long
    ) = onBandwidthSample(
        eventTime.realtimeMs,
        totalLoadTimeMs,
        totalBytesLoaded,
        bitrateEstimate
    )

    /** One segment load sample; split out so a JVM test needs no EventTime. */
    internal fun onBandwidthSample(
        realtimeMs: Long,
        totalLoadTimeMs: Int,
        totalBytesLoaded: Long,
        bitrateEstimate: Long
    ) {
        if (seekQuiet(realtimeMs)) return
        val measured = if (totalLoadTimeMs > 0 && totalBytesLoaded > 0L) {
            totalBytesLoaded * 8_000L / totalLoadTimeMs
        } else {
            0L
        }
        publish(monitor.onThroughput(realtimeMs, measured.takeIf { it > 0L } ?: bitrateEstimate))
    }

    /** A live rebuffer counts only after playback reached READY. */
    internal fun onPlaybackState(realtimeMs: Long, playbackState: Int) {
        when (playbackState) {
            Player.STATE_READY -> reachedReady = true
            Player.STATE_BUFFERING -> if (reachedReady && !seekQuiet(realtimeMs)) {
                publish(monitor.onRebuffer(realtimeMs))
            }
        }
    }

    fun onBufferLevel(nowMs: Long, bufferMs: Long): LiveAntiBurstDecision =
        if (seekQuiet(nowMs)) {
            LiveAntiBurstDecision(rateCapBps, LiveAntiBurstAction.NONE, burstDetected = false, reason = "user seek")
        } else {
            monitor.onBufferLevel(nowMs, bufferMs).also(::publish)
        }

    private fun publish(decision: LiveAntiBurstDecision) {
        rateCapBps = decision.capBps
        if (decision.action == LiveAntiBurstAction.NONE) return
        Log.i(
            TAG,
            "Live anti-burst · ${decision.action.name.lowercase()} · " +
                "${decision.capBps / 1_000} kbps · ${decision.reason}"
        )
    }

    private companion object {
        const val TAG = "StreamLine:player"
    }
}
