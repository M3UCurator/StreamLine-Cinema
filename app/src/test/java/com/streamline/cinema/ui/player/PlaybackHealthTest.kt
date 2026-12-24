package com.streamline.cinema.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackHealthTest {

    private fun sample(
        wallMs: Long,
        positionMs: Long,
        playing: Boolean = true,
        frameOffsetUs: Long = 0L,
        frames: Int = 0,
        software: Boolean = false,
        audioUnderruns: Int = 0
    ) = PlaybackHealthSample(
        wallMs = wallMs,
        positionMs = positionMs,
        playing = playing,
        audioUnderruns = audioUnderruns,
        videoFrameProcessingOffsetUs = frameOffsetUs,
        renderedVideoFrames = frames,
        softwareDecoder = software
    )

    @Test
    fun steadyPlaybackReportsNoIssue() {
        val monitor = PlaybackHealthMonitor()
        assertNull(monitor.sample(sample(0L, 10_000L)))
        assertNull(monitor.sample(sample(500L, 10_500L)))
        assertNull(monitor.sample(sample(1_000L, 11_000L)))
        assertNull(monitor.sample(sample(1_500L, 11_500L)))
    }

    @Test
    fun sustainedClockDriftIsReported() {
        val monitor = PlaybackHealthMonitor()
        assertNull(monitor.sample(sample(0L, 0L)))
        assertNull(monitor.sample(sample(1_000L, 3_000L)))
        val issue = monitor.sample(sample(2_000L, 6_000L))
        assertEquals(PlaybackHealthIssueKind.AV_CLOCK_DRIFT, issue?.kind)
    }

    @Test
    fun backwardJumpIsSegmentDiscontinuity() {
        val monitor = PlaybackHealthMonitor()
        assertNull(monitor.sample(sample(0L, 10_000L)))
        val issue = monitor.sample(sample(1_000L, 8_000L))
        assertEquals(PlaybackHealthIssueKind.SEGMENT_DISCONTINUITY, issue?.kind)
    }

    @Test
    fun unexpectedForwardJumpIsSegmentDiscontinuity() {
        val monitor = PlaybackHealthMonitor()
        assertNull(monitor.sample(sample(0L, 10_000L)))
        val issue = monitor.sample(sample(1_000L, 15_000L))
        assertEquals(PlaybackHealthIssueKind.SEGMENT_DISCONTINUITY, issue?.kind)
    }

    @Test
    fun pausedPlaybackDoesNotReportDrift() {
        val monitor = PlaybackHealthMonitor()
        assertNull(monitor.sample(sample(0L, 10_000L, playing = false)))
        assertNull(monitor.sample(sample(1_000L, 10_000L, playing = false)))
    }

    @Test
    fun videoFrameProcessingOffsetIsReportedAsClockDrift() {
        val monitor = PlaybackHealthMonitor()
        assertNull(monitor.sample(sample(0L, 0L)))
        val issue = monitor.sample(
            sample(1_000L, 1_000L, frameOffsetUs = 100_000L, frames = 1)
        )
        assertEquals(PlaybackHealthIssueKind.AV_CLOCK_DRIFT, issue?.kind)
    }

    @Test
    fun softwareDecoderIsReportedOnce() {
        val monitor = PlaybackHealthMonitor()
        val issue = monitor.sample(sample(0L, 0L, software = true))
        assertEquals(PlaybackHealthIssueKind.SOFTWARE_VIDEO_DECODER, issue?.kind)
        assertNull(monitor.sample(sample(1_000L, 1_000L, software = true)))
    }

    @Test
    fun sustainedAudioUnderrunsAreReported() {
        val monitor = PlaybackHealthMonitor()
        assertNull(monitor.sample(sample(0L, 5_000L, audioUnderruns = 0)))
        // One rising sample can be a seek; the second consecutive one while the
        // playhead stays put is the fault that recovery should handle.
        assertNull(monitor.sample(sample(1_000L, 5_000L, audioUnderruns = 1)))
        val issue = monitor.sample(sample(2_000L, 5_000L, audioUnderruns = 2))
        assertEquals(PlaybackHealthIssueKind.AUDIO_UNDERRUN, issue?.kind)
    }

    @Test
    fun risingAudioUnderrunsWithAMovingPlayheadDoNotRecover() {
        val monitor = PlaybackHealthMonitor()
        assertNull(monitor.sample(sample(0L, 0L, audioUnderruns = 0)))
        assertNull(monitor.sample(sample(1_000L, 1_000L, audioUnderruns = 1)))
        assertNull(monitor.sample(sample(2_000L, 2_000L, audioUnderruns = 2)))
        assertNull(monitor.sample(sample(3_000L, 3_000L, audioUnderruns = 3)))
    }

    @Test
    fun resetClearsPendingDriftStreak() {
        val monitor = PlaybackHealthMonitor()
        assertNull(monitor.sample(sample(0L, 0L)))
        assertNull(monitor.sample(sample(1_000L, 3_000L)))
        monitor.reset()
        assertNull(monitor.sample(sample(2_000L, 6_000L)))
    }
}
