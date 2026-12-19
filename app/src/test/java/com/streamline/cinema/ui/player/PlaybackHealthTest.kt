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
        software: Boolean = false
    ) = PlaybackHealthSample(
        wallMs = wallMs,
        positionMs = positionMs,
        playing = playing,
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
    fun resetClearsPendingDriftStreak() {
        val monitor = PlaybackHealthMonitor()
        assertNull(monitor.sample(sample(0L, 0L)))
        assertNull(monitor.sample(sample(1_000L, 3_000L)))
        monitor.reset()
        assertNull(monitor.sample(sample(2_000L, 6_000L)))
    }
}
