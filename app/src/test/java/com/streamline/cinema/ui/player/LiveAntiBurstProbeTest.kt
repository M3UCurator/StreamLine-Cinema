package com.streamline.cinema.ui.player

import androidx.media3.common.Player
import com.streamline.cinema.data.AppSettings
import com.streamline.cinema.data.DecoderType
import com.streamline.cinema.data.StreamQualityPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Media3 event path: load samples, buffer polling, rebuffers and the resulting ceiling. */
class LiveAntiBurstProbeTest {

    private fun probe() = LiveAntiBurstProbe(LiveAntiBurstMonitor())

    // One load of 1 s that measured [bitrateBps] bits/s.
    private fun LiveAntiBurstProbe.feedLoad(atMs: Long, bitrateBps: Long) {
        val bytes = bitrateBps / 8L
        onBandwidthSample(
            realtimeMs = atMs,
            totalLoadTimeMs = 1_000,
            totalBytesLoaded = bytes,
            bitrateEstimate = bitrateBps
        )
    }

    @Test
    fun bandwidthSamplesDetectABurstAndUpdateTheRateCap() {
        val probe = probe()
        repeat(6) { index -> probe.feedLoad(index * 1_000L, 6_000_000L) }
        assertEquals(Int.MAX_VALUE, probe.rateCapBps)

        // A fast load alone is normal: no cap.
        probe.feedLoad(6_000L, 14_000_000L)
        assertEquals(Int.MAX_VALUE, probe.rateCapBps)

        // The slow load after the spike lowers the ceiling: 2 Mbps * 0.7.
        probe.feedLoad(7_000L, 2_000_000L)
        assertEquals(1_400_000, probe.rateCapBps)
    }

    @Test
    fun aZeroTimeLoadFallsBackToTheSmoothedEstimate() {
        val probe = probe()
        repeat(6) { index -> probe.feedLoad(index * 1_000L, 6_000_000L) }
        // Total load time 0 means Media3's estimate is the only sample.
        probe.onBandwidthSample(
            realtimeMs = 6_000L,
            totalLoadTimeMs = 0,
            totalBytesLoaded = 0L,
            bitrateEstimate = 2_000_000L
        )
        assertEquals(Int.MAX_VALUE, probe.rateCapBps)
    }

    @Test
    fun bufferPollingLowersThenRecoversTheRateCap() {
        val probe = probe()
        repeat(6) { index -> probe.feedLoad(index * 1_000L, 8_000_000L) }
        // A healthy buffer arms the low-buffer detector.
        probe.onBufferLevel(4_000L, 30_000L)

        // A low forward buffer lowers the ceiling: 8 Mbps * 0.7.
        probe.onBufferLevel(5_000L, 3_000L)
        assertEquals(5_600_000, probe.rateCapBps)

        // Still inside the recovery hold: no change.
        probe.onBufferLevel(20_000L, 30_000L)
        assertEquals(5_600_000, probe.rateCapBps)

        // Healthy buffer past the hold: one 25% step up.
        probe.onBufferLevel(30_000L, 30_000L)
        assertEquals(7_000_000, probe.rateCapBps)

        probe.onBufferLevel(45_000L, 30_000L)
        assertEquals(8_750_000, probe.rateCapBps)
    }

    @Test
    fun rebufferLowersTheCapOnlyAfterPlaybackReachedReady() {
        val probe = probe()
        repeat(6) { index -> probe.feedLoad(index * 1_000L, 8_000_000L) }

        // Buffering during the initial open is not a rebuffer.
        probe.onPlaybackState(100L, Player.STATE_BUFFERING)
        assertEquals(Int.MAX_VALUE, probe.rateCapBps)

        probe.onPlaybackState(200L, Player.STATE_READY)
        probe.onPlaybackState(6_000L, Player.STATE_BUFFERING)
        assertEquals(5_600_000, probe.rateCapBps)
    }

    @Test
    fun userSeekIgnoresRebufferAndLowBufferUntilTheQuietWindowEnds() {
        val probe = probe()
        repeat(6) { index -> probe.feedLoad(index * 1_000L, 8_000_000L) }
        probe.onBufferLevel(4_000L, 30_000L)
        probe.onPlaybackState(200L, Player.STATE_READY)

        probe.onUserSeek(1_000L)
        // A seek can look like a throughput burst, a rebuffer or a low buffer.
        probe.feedLoad(1_000L, 20_000_000L)
        probe.feedLoad(2_000L, 1_000_000L)
        probe.onPlaybackState(2_500L, Player.STATE_BUFFERING)
        probe.onBufferLevel(3_000L, 1_000L)
        assertEquals(Int.MAX_VALUE, probe.rateCapBps)

        // After the quiet window, a real rebuffer lowers the cap again.
        probe.onPlaybackState(12_000L, Player.STATE_BUFFERING)
        assertEquals(5_600_000, probe.rateCapBps)
    }

    @Test
    fun probeRateCapReachesTheVideoCeilingAndRecoversWithTheBuffer() {
        val profile = playbackProfile(
            settings = AppSettings(),
            decoder = DecoderType.AUTO,
            adaptive = true,
            lowRam = false
        )
        val probe = probe()
        repeat(6) { index -> probe.feedLoad(index * 1_000L, 6_000_000L) }
        probe.feedLoad(6_000L, 14_000_000L)
        probe.feedLoad(7_000L, 2_000_000L)
        assertEquals(1_400_000, probe.rateCapBps)

        // The probe's cap becomes the video ceiling ABR works under.
        val capped = effectiveVideoCeiling(
            StreamQualityPreset.AUTO,
            profile,
            antiBurstCapBps = probe.rateCapBps
        )
        assertEquals(1_400_000, capped.maxBitrate)

        // A healthy buffer lifts the ceiling, and the next ceiling follows it.
        probe.onBufferLevel(27_000L, 30_000L)
        assertEquals(1_750_000, probe.rateCapBps)
        val recovered = effectiveVideoCeiling(
            StreamQualityPreset.AUTO,
            profile,
            antiBurstCapBps = probe.rateCapBps
        )
        assertEquals(1_750_000, recovered.maxBitrate)
        assertTrue(recovered.maxBitrate > capped.maxBitrate)
    }
}
