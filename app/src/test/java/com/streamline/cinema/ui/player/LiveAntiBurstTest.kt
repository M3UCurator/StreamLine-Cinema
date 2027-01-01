package com.streamline.cinema.ui.player

import com.streamline.cinema.data.AppSettings
import com.streamline.cinema.data.BandwidthCap
import com.streamline.cinema.data.BufferTier
import com.streamline.cinema.data.DecoderType
import com.streamline.cinema.data.StreamQualityPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveAntiBurstTest {

    @Test
    fun liveWindowReachesSixtySecondAntiBurstBuffer() {
        assertEquals(60_000, LIVE_MAX_BUFFER_MS)
        assertEquals(LIVE_ANTI_BURST_MAX_BUFFER_MS, LIVE_MAX_BUFFER_MS)
        val window = bufferWindow(
            BufferTier.BALANCED,
            adaptive = true,
            lowLatency = true,
            lowRam = false,
            live = true
        )
        assertEquals(60_000, window.maxBufferMs)
        assertTrue(window.minBufferMs >= window.bufferForPlaybackAfterRebufferMs)
        assertEquals(0, window.backBufferMs)
    }

    @Test
    fun stableDeliveryKeepsTheCeilingUnchanged() {
        val monitor = LiveAntiBurstMonitor()
        repeat(8) { index ->
            val decision = monitor.onThroughput(index * 2_000L, 6_000_000L)
            assertEquals(LiveAntiBurstAction.NONE, decision.action)
            assertFalse(decision.burstDetected)
        }
        assertEquals(Int.MAX_VALUE, monitor.currentCapBps)
        assertEquals(Int.MAX_VALUE, monitor.onBufferLevel(30_000L, 25_000L).capBps)
    }

    @Test
    fun spikeFollowedByDropLowersTheBitrateCeiling() {
        val monitor = LiveAntiBurstMonitor()
        repeat(6) { monitor.onThroughput(it * 1_000L, 6_000_000L) }

        // A fast delivery on its own is normal and must not cap the stream.
        val spike = monitor.onThroughput(6_000L, 14_000_000L)
        assertEquals(LiveAntiBurstAction.NONE, spike.action)
        assertFalse(spike.burstDetected)
        assertEquals(Int.MAX_VALUE, spike.capBps)

        // The next slow delivery is the burst symptom: 2 Mbps * 0.7 headroom.
        val drop = monitor.onThroughput(7_000L, 2_000_000L)
        assertTrue(drop.burstDetected)
        assertEquals(LiveAntiBurstAction.REDUCE, drop.action)
        assertEquals(1_400_000, drop.capBps)
        assertEquals(1_400_000, monitor.currentCapBps)
    }

    @Test
    fun rebufferLowersCeilingToSafeShareOfMeasuredRate() {
        val monitor = LiveAntiBurstMonitor()
        repeat(6) { monitor.onThroughput(it * 1_000L, 8_000_000L) }
        val decision = monitor.onRebuffer(6_000L)
        assertEquals(LiveAntiBurstAction.REDUCE, decision.action)
        assertEquals(5_600_000, decision.capBps)
    }

    @Test
    fun lowBufferLowersCeilingAndHealthyBufferRecoversSlowly() {
        val monitor = LiveAntiBurstMonitor()
        repeat(6) { monitor.onThroughput(it * 1_000L, 8_000_000L) }
        // A healthy buffer arms the low-buffer detector.
        assertEquals(LiveAntiBurstAction.NONE, monitor.onBufferLevel(4_000L, 25_000L).action)

        val low = monitor.onBufferLevel(5_000L, 3_000L)
        assertEquals(LiveAntiBurstAction.REDUCE, low.action)
        assertEquals(5_600_000, low.capBps)

        // Still inside the recovery hold: no rise.
        assertEquals(LiveAntiBurstAction.NONE, monitor.onBufferLevel(20_000L, 30_000L).action)
        assertEquals(5_600_000, monitor.currentCapBps)

        // After the hold and the step interval the ceiling climbs 25%.
        val recovered = monitor.onBufferLevel(30_000L, 30_000L)
        assertEquals(LiveAntiBurstAction.RECOVER, recovered.action)
        assertEquals(7_000_000, recovered.capBps)
        val second = monitor.onBufferLevel(45_000L, 30_000L)
        assertEquals(LiveAntiBurstAction.RECOVER, second.action)
        assertEquals(8_750_000, second.capBps)
    }

    @Test
    fun ceilingNeverDropsBelowTheMinimumBitrate() {
        val monitor = LiveAntiBurstMonitor()
        repeat(6) { monitor.onThroughput(it * 1_000L, 2_000_000L) }
        monitor.onThroughput(6_000L, 100_000L)
        val decision = monitor.onRebuffer(7_000L)
        assertEquals(LiveAntiBurstAction.REDUCE, decision.action)
        assertEquals(LIVE_ANTI_BURST_MIN_BITRATE_BPS.toInt(), decision.capBps)
    }

    @Test
    fun reduceCooldownPreventsRapidStepDowns() {
        val monitor = LiveAntiBurstMonitor()
        repeat(6) { monitor.onThroughput(it * 1_000L, 8_000_000L) }
        val first = monitor.onRebuffer(6_000L)
        assertEquals(LiveAntiBurstAction.REDUCE, first.action)
        // 1 s later, inside the 2 s cooldown: no second step.
        val second = monitor.onRebuffer(7_000L)
        assertEquals(LiveAntiBurstAction.NONE, second.action)
        assertEquals(first.capBps, second.capBps)
    }

    @Test
    fun startupBufferFillIsNotABurstSymptom() {
        val monitor = LiveAntiBurstMonitor()
        repeat(6) { monitor.onThroughput(it * 1_000L, 8_000_000L) }

        // The live open starts at the 1.5 s start gate and climbs: no cap yet.
        val open = monitor.onBufferLevel(5_000L, 1_500L)
        assertEquals(LiveAntiBurstAction.NONE, open.action)
        assertEquals(LiveAntiBurstAction.NONE, monitor.onBufferLevel(6_000L, 2_500L).action)
        assertEquals(LiveAntiBurstAction.NONE, monitor.onBufferLevel(7_000L, 4_000L).action)
        assertEquals(Int.MAX_VALUE, monitor.currentCapBps)

        // A buffer that stays low past the grace time is a symptom.
        val late = monitor.onBufferLevel(25_000L, 2_000L)
        assertEquals(LiveAntiBurstAction.REDUCE, late.action)
        assertEquals(5_600_000, late.capBps)
    }

    @Test
    fun lowRamLiveMemoryIsCappedAndThresholdsFollowThePlannedWindow() {
        val lowRam = playbackProfile(
            settings = AppSettings(),
            decoder = DecoderType.AUTO,
            adaptive = true,
            lowRam = true,
            maxMemoryBytes = 256L * 1024 * 1024,
            live = true
        )
        val plan = planBuffer(lowRam.window, lowRam.byteBudget, lowRam.bandwidthCap.bitsPerSecond)
        val budget = requireNotNull(lowRam.byteBudget)

        // The 60 s request is shortened to what the low-RAM byte budget holds.
        assertTrue(plan.windowExceedsBudget)
        assertEquals(6_710, plan.window.maxBufferMs)
        val held = plan.window.maxBufferMs.toLong() * (REFERENCE_BITRATE_BPS / 8_000)
        assertTrue(held <= budget.effectiveBytes)
        assertTrue(!plan.window.prioritizeTimeOverSizeThresholds)

        // The thresholds scale to the planned window, so the shorter buffer can
        // still count as healthy and is not capped on every poll.
        val low = liveAntiBurstLowBufferMs(plan.window.maxBufferMs)
        val healthy = liveAntiBurstHealthyBufferMs(plan.window.maxBufferMs)
        assertTrue(low < LIVE_ANTI_BURST_LOW_BUFFER_MS)
        assertTrue(healthy < LIVE_ANTI_BURST_HEALTHY_BUFFER_MS)
        assertTrue(low < healthy)
        assertTrue(healthy <= plan.window.maxBufferMs)
        // The full 60 s window keeps the original thresholds.
        assertEquals(LIVE_ANTI_BURST_LOW_BUFFER_MS, liveAntiBurstLowBufferMs(60_000))
        assertEquals(LIVE_ANTI_BURST_HEALTHY_BUFFER_MS, liveAntiBurstHealthyBufferMs(60_000))

        val monitor = LiveAntiBurstMonitor(lowBufferMs = low, healthyBufferMs = healthy)
        repeat(6) { monitor.onThroughput(it * 1_000L, 8_000_000L) }
        // A buffer near the planned ceiling is healthy, not low.
        assertEquals(LiveAntiBurstAction.NONE, monitor.onBufferLevel(5_000L, 5_000L).action)
        assertEquals(Int.MAX_VALUE, monitor.currentCapBps)
        // A drained buffer still lowers the cap.
        val drained = monitor.onBufferLevel(6_000L, 1_000L)
        assertEquals(LiveAntiBurstAction.REDUCE, drained.action)
        assertEquals(5_600_000, drained.capBps)
        // And a buffer near the planned ceiling recovers after the hold.
        assertEquals(LiveAntiBurstAction.NONE, monitor.onBufferLevel(20_000L, 5_000L).action)
        assertEquals(LiveAntiBurstAction.RECOVER, monitor.onBufferLevel(27_000L, 5_000L).action)
    }

    @Test
    fun antiBurstCapCombinesWithTheOtherVideoCeilings() {
        val profile = playbackProfile(
            settings = AppSettings(),
            decoder = DecoderType.AUTO,
            adaptive = true,
            lowRam = false
        )
        val burstCapped = effectiveVideoCeiling(
            StreamQualityPreset.AUTO,
            profile,
            antiBurstCapBps = 2_000_000
        )
        assertEquals(2_000_000, burstCapped.maxBitrate)

        // The lowest ceiling wins: a 5 Mbps bandwidth cap beats a 9 Mbps
        // anti-burst ceiling, and a 2 Mbps anti-burst cap beats a 5 Mbps cap.
        val bandwidthWins = effectiveVideoCeiling(
            StreamQualityPreset.AUTO,
            profile.copy(bandwidthCap = BandwidthCap.MBPS5),
            antiBurstCapBps = 9_000_000
        )
        assertEquals(BandwidthCap.MBPS5.bitsPerSecond, bandwidthWins.maxBitrate)
        val antiBurstWins = effectiveVideoCeiling(
            StreamQualityPreset.AUTO,
            profile.copy(bandwidthCap = BandwidthCap.MBPS10),
            antiBurstCapBps = 2_000_000
        )
        assertEquals(2_000_000, antiBurstWins.maxBitrate)

        // Auto leaves the anti-burst cap off.
        assertEquals(
            Int.MAX_VALUE,
            effectiveVideoCeiling(StreamQualityPreset.AUTO, profile).maxBitrate
        )
    }
}
