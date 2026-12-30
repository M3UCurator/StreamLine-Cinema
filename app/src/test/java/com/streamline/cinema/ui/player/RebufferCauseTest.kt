package com.streamline.cinema.ui.player

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RebufferCauseTest {

    @Test
    fun loadErrorJustBeforeTheStallIsTheCause() {
        val tracker = RebufferCauseTracker()
        tracker.onLoadError(1_000L, "SocketTimeoutException")
        val report = tracker.onRebufferStart(2_000L)
        assertEquals(RebufferCause.LOAD_ERROR, report.cause)
        assertTrue(report.detail.contains("SocketTimeoutException"))
    }

    @Test
    fun variantSwitchJustBeforeTheStallIsTheCause() {
        val tracker = RebufferCauseTracker()
        tracker.onVariantSwitch(1_000L, 6_000_000)
        val report = tracker.onRebufferStart(2_000L)
        assertEquals(RebufferCause.VARIANT_SWITCH, report.cause)
        assertTrue(report.detail.contains("6000 kbps"))
    }

    @Test
    fun lowBandwidthEstimateIsTheCauseWhenTheSwitchIsStale() {
        val tracker = RebufferCauseTracker()
        tracker.onVariantSwitch(1_000L, 8_000_000)
        tracker.onBandwidthEstimate(7_000L, 2_000_000)
        val report = tracker.onRebufferStart(8_000L)
        assertEquals(RebufferCause.LOW_BANDWIDTH, report.cause)
        assertTrue(report.detail.contains("estimate 2000 kbps"))
        assertTrue(report.detail.contains("rendition 8000 kbps"))
    }

    @Test
    fun decoderDropsJustBeforeTheStallAreTheCause() {
        val tracker = RebufferCauseTracker()
        tracker.onDroppedFrames(1_000L, 12)
        assertEquals(RebufferCause.DECODER, tracker.onRebufferStart(2_000L).cause)
    }

    @Test
    fun noRecentEventFallsBackToBufferEmpty() {
        val tracker = RebufferCauseTracker()
        val report = tracker.onRebufferStart(2_000L)
        assertEquals(RebufferCause.BUFFER_EMPTY, report.cause)
        assertEquals("no recent load or variant event", report.detail)
    }

    @Test
    fun staleEventsDoNotClassifyANewRebuffer() {
        val tracker = RebufferCauseTracker()
        tracker.onLoadError(1_000L, "IOException")
        assertEquals(RebufferCause.BUFFER_EMPTY, tracker.onRebufferStart(20_000L).cause)
    }

    @Test
    fun oneRebufferConsumesTheRecentCause() {
        val tracker = RebufferCauseTracker()
        tracker.onVariantSwitch(1_000L, 6_000_000)
        assertEquals(RebufferCause.VARIANT_SWITCH, tracker.onRebufferStart(2_000L).cause)
        assertEquals(RebufferCause.BUFFER_EMPTY, tracker.onRebufferStart(3_000L).cause)
    }

    @Test
    fun initialBufferingIsNotARebuffer() {
        val probe = RebufferCauseProbe()
        probe.onPlaybackState(0L, Player.STATE_BUFFERING)
        assertNull(probe.lastCause)
        assertEquals(0, probe.rebufferCount)
    }

    @Test
    fun probeReportsTheCauseOfARebufferAfterReady() {
        val probe = RebufferCauseProbe()
        probe.onPlaybackState(0L, Player.STATE_READY)
        probe.onLoadFailed(1_000L, "SocketTimeoutException")
        probe.onPlaybackState(2_000L, Player.STATE_BUFFERING)
        assertEquals(RebufferCause.LOAD_ERROR, probe.lastCause)
        assertEquals(1, probe.rebufferCount)
    }

    @Test
    fun formatChangeBeforeReadyIsNotAVariantSwitch() {
        val probe = RebufferCauseProbe()
        probe.onFormatChanged(0L, 6_000_000)
        probe.onPlaybackState(100L, Player.STATE_READY)
        probe.onPlaybackState(200L, Player.STATE_BUFFERING)
        assertEquals(RebufferCause.BUFFER_EMPTY, probe.lastCause)
    }

    @Test
    fun formatChangeAfterReadyIsAVariantSwitch() {
        val probe = RebufferCauseProbe()
        probe.onPlaybackState(0L, Player.STATE_READY)
        probe.onFormatChanged(1_000L, 8_000_000)
        probe.onPlaybackState(2_000L, Player.STATE_BUFFERING)
        assertEquals(RebufferCause.VARIANT_SWITCH, probe.lastCause)
    }
}
