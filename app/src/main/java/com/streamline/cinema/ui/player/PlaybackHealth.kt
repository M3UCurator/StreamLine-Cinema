package com.streamline.cinema.ui.player

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.AnalyticsListener
import kotlin.math.abs

/** One health sample taken from a running player. */
internal data class PlaybackHealthSample(
    val wallMs: Long,
    val positionMs: Long,
    val playing: Boolean,
    val speed: Float = 1f,
    val audioUnderruns: Int = 0,
    val droppedFrames: Long = 0L,
    val videoFrameProcessingOffsetUs: Long = 0L,
    val renderedVideoFrames: Int = 0,
    val softwareDecoder: Boolean = false
)

internal enum class PlaybackHealthIssueKind(val label: String) {
    AV_CLOCK_DRIFT("A/V clock drift"),
    SEGMENT_DISCONTINUITY("Segment-boundary discontinuity"),
    AUDIO_UNDERRUN("Audio underrun"),
    SOFTWARE_VIDEO_DECODER("Software video decoder")
}

internal data class PlaybackHealthIssue(
    val kind: PlaybackHealthIssueKind,
    val detail: String
)

/**
 * Detects two failure classes that Media3 treats as silent:
 *
 * - A/V clock drift: the playback clock slips against wall time while playing,
 *   or video frames are being scheduled far from their presentation time.
 * - Segment-boundary discontinuity: the decoder jumps forward or backward
 *   across a segment boundary without a user seek. Call [reset] on every user
 *   seek, scrub and source switch before feeding the next sample.
 */
internal class PlaybackHealthMonitor(
    private val clockDriftThresholdMs: Long = 1_500L,
    private val discontinuityThresholdMs: Long = 3_000L,
    private val frameOffsetThresholdMs: Long = 80L,
    private val issueCooldownMs: Long = 15_000L,
    private val underrunPlayheadStallMs: Long = 250L
) {
    private var previous: PlaybackHealthSample? = null
    private var driftStreak = 0
    private var audioUnderrunStreak = 0
    private var lastIssueAtMs = Long.MIN_VALUE
    private var lastIssueKind: PlaybackHealthIssueKind? = null
    private var softwareReported = false

    fun reset() {
        previous = null
        driftStreak = 0
        audioUnderrunStreak = 0
    }

    fun sample(sample: PlaybackHealthSample): PlaybackHealthIssue? {
        if (sample.playing && sample.softwareDecoder && !softwareReported) {
            softwareReported = true
            return PlaybackHealthIssue(
                PlaybackHealthIssueKind.SOFTWARE_VIDEO_DECODER,
                "Software video decoder is active"
            )
        }
        val previousSample = previous
        previous = sample
        if (previousSample == null) return null
        if (!sample.playing || !previousSample.playing) {
            driftStreak = 0
            audioUnderrunStreak = 0
            return null
        }
        // One underrun can be a seek or a single late frame. Two consecutive
        // samples with a growing counter mean the audio clock is losing data,
        // but only a stopped playhead makes that a real stall. A moving
        // playhead with a rising counter can be normal decoder catch-up.
        val positionDelta = sample.positionMs - previousSample.positionMs
        val playheadStopped = abs(positionDelta) < underrunPlayheadStallMs
        if (sample.audioUnderruns > previousSample.audioUnderruns && playheadStopped) {
            audioUnderrunStreak += 1
        } else {
            audioUnderrunStreak = 0
        }
        if (audioUnderrunStreak >= 2) {
            audioUnderrunStreak = 0
            return issue(
                PlaybackHealthIssueKind.AUDIO_UNDERRUN,
                "audio underruns rose to ${sample.audioUnderruns} while the playhead stayed put",
                sample.wallMs
            )
        }
        val wallDelta = sample.wallMs - previousSample.wallMs
        if (wallDelta <= 0L || wallDelta > 10_000L) {
            driftStreak = 0
            return null
        }
        val speed = sample.speed.takeIf { it > 0f } ?: 1f
        val expectedDelta = (wallDelta * speed).toLong()
        val drift = positionDelta - expectedDelta
        if (positionDelta < -1_000L || abs(drift) > discontinuityThresholdMs) {
            driftStreak = 0
            return issue(
                PlaybackHealthIssueKind.SEGMENT_DISCONTINUITY,
                "playhead moved $positionDelta ms in $wallDelta ms (drift $drift ms)",
                sample.wallMs
            )
        }
        val averageFrameOffsetMs = if (sample.renderedVideoFrames > 0) {
            sample.videoFrameProcessingOffsetUs / sample.renderedVideoFrames / 1_000L
        } else {
            0L
        }
        if (abs(averageFrameOffsetMs) > frameOffsetThresholdMs) {
            driftStreak = 0
            return issue(
                PlaybackHealthIssueKind.AV_CLOCK_DRIFT,
                "video frame offset ${averageFrameOffsetMs} ms",
                sample.wallMs
            )
        }
        if (abs(drift) > clockDriftThresholdMs) driftStreak++ else driftStreak = 0
        if (driftStreak >= 2) {
            return issue(
                PlaybackHealthIssueKind.AV_CLOCK_DRIFT,
                "playback clock drifted $drift ms over $wallDelta ms",
                sample.wallMs
            )
        }
        return null
    }

    private fun issue(
        kind: PlaybackHealthIssueKind,
        detail: String,
        nowMs: Long
    ): PlaybackHealthIssue? {
        if (kind == lastIssueKind && nowMs - lastIssueAtMs < issueCooldownMs) return null
        lastIssueKind = kind
        lastIssueAtMs = nowMs
        return PlaybackHealthIssue(kind, detail)
    }
}

/** Collects Media3 counters and the decoder type the health monitor needs without polling. */
@OptIn(UnstableApi::class)
internal class PlaybackHealthProbe : AnalyticsListener {
    @Volatile var audioUnderruns: Int = 0
        private set
    @Volatile var droppedFrames: Long = 0L
        private set
    @Volatile var videoFrameProcessingOffsetUs: Long = 0L
        private set
    @Volatile var renderedVideoFrames: Int = 0
        private set
    @Volatile var softwareDecoder: Boolean = false
        private set

    override fun onVideoDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long
    ) {
        softwareDecoder = DecoderProbe.isSoftwareVideoDecoder(decoderName)
    }

    override fun onAudioUnderrun(
        eventTime: AnalyticsListener.EventTime,
        bufferSize: Int,
        bufferSizeMs: Long,
        elapsedSinceLastFeedMs: Long
    ) {
        audioUnderruns++
    }

    override fun onDroppedVideoFrames(
        eventTime: AnalyticsListener.EventTime,
        droppedFrames: Int,
        elapsedMs: Long
    ) {
        this.droppedFrames += droppedFrames.toLong()
    }

    override fun onVideoFrameProcessingOffset(
        eventTime: AnalyticsListener.EventTime,
        totalProcessingOffsetUs: Long,
        frameCount: Int
    ) {
        videoFrameProcessingOffsetUs = totalProcessingOffsetUs
        renderedVideoFrames = frameCount
    }
}
