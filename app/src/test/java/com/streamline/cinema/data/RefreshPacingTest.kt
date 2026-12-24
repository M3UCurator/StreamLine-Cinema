package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshPacingTest {

    @Test
    fun playlistGateServesCachedCopyInsideTargetDuration() {
        val gate = PlaylistRefreshGate()
        val body = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXT-X-MEDIA-SEQUENCE:10\n#EXTINF:6,\nseg10.ts\n"
            .toByteArray()
        assertNull(gate.cached("stream", nowMs = 0L))
        gate.record("stream", body, nowMs = 1_000L)

        assertNotNull(gate.cached("stream", nowMs = 3_000L))
        assertNull(gate.cached("stream", nowMs = 7_000L))
    }

    @Test
    fun shortSegmentsUseHalfTheTargetDuration() {
        val gate = PlaylistRefreshGate()
        val body = "#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXT-X-MEDIA-SEQUENCE:1\n#EXTINF:2,\nseg1.ts\n"
            .toByteArray()
        gate.record("short", body, nowMs = 0L)
        assertNotNull(gate.cached("short", nowMs = 500L))
        assertNull(gate.cached("short", nowMs = 1_000L))
    }

    @Test
    fun noOpRefreshLengthensTheNextPollAndChangeResetsIt() {
        val gate = PlaylistRefreshGate()
        val first = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXT-X-MEDIA-SEQUENCE:10\n#EXTINF:6,\nseg10.ts\n"
            .toByteArray()
        val same = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXT-X-MEDIA-SEQUENCE:10\n#EXTINF:6,\nseg10.ts\n"
            .toByteArray()
        val changed = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXT-X-MEDIA-SEQUENCE:11\n#EXTINF:6,\nseg11.ts\n"
            .toByteArray()

        gate.record("live", first, nowMs = 0L)
        // The first no-op at 6 s stretches the next window to 7.5 s.
        gate.record("live", same, nowMs = 6_000L)
        assertNotNull(gate.cached("live", nowMs = 7_000L))
        assertNull(gate.cached("live", nowMs = 13_500L))

        gate.record("live", changed, nowMs = 13_500L)
        // A real segment advance resets the stretch back to 6 s.
        assertNotNull(gate.cached("live", nowMs = 19_000L))
        assertNull(gate.cached("live", nowMs = 19_500L))
    }

    @Test
    fun targetDurationDefaultsWhenMissing() {
        assertNull(targetDurationMs("#EXTM3U\n#EXTINF:6,\nseg.ts\n"))
        assertEquals(6_000L, targetDurationMs("#extm3u\n#ext-x-targetduration:6\n"))
        assertEquals(1500L, targetDurationMs("#EXTM3U\n#EXT-X-TARGETDURATION:1.5\n"))
        assertNull(targetDurationMs("#EXTM3U\n#EXT-X-TARGETDURATION:0\n"))
    }

    @Test
    fun shortcutTargetDurationBecomesDefaultInterval() {
        val gate = PlaylistRefreshGate()
        val body = "#EXTM3U\n#EXTINF:6,\nseg.ts\n".toByteArray()
        gate.record("plain", body, nowMs = 0L)
        assertNotNull(gate.cached("plain", nowMs = 5_900L))
        assertNull(gate.cached("plain", nowMs = 6_000L))
    }

    @Test
    fun clearingOneStreamLeavesOtherPlaylistPacingAlone() {
        val gate = PlaylistRefreshGate()
        val body = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXT-X-MEDIA-SEQUENCE:10\n#EXTINF:6,\nseg10.ts\n"
            .toByteArray()
        gate.record("stream-a|https://cdn/a.m3u8", body, nowMs = 0L)
        gate.record("stream-b|https://cdn/b.m3u8", body, nowMs = 0L)

        gate.clearStream("stream-a")

        assertNull(gate.cached("stream-a|https://cdn/a.m3u8", nowMs = 1_000L))
        assertNotNull(gate.cached("stream-b|https://cdn/b.m3u8", nowMs = 1_000L))
    }

    @Test
    fun refreshPacerSkipsFreshAndRateLimitedDownloads() {
        val pacer = RefreshPacer(minIntervalMs = 60_000L, maxBackoffMs = 30 * 60_000L)
        // No previous load means the first download always runs.
        assertFalse(pacer.shouldSkip("source", nowMs = 1_000L, lastLoadedAtMs = 0L))

        assertTrue(pacer.shouldSkip("source", nowMs = 30_000L, lastLoadedAtMs = 1_000L))
        assertFalse(pacer.shouldSkip("source", nowMs = 61_000L, lastLoadedAtMs = 1_000L))

        pacer.noteRateLimited("source", nowMs = 61_000L, retryAfterMs = 120_000L)
        assertTrue(pacer.shouldSkip("source", nowMs = 100_000L, lastLoadedAtMs = 0L))
        assertEquals(81_000L, pacer.waitMs("source", nowMs = 100_000L))
        assertEquals(81_000L, pacer.rateLimitedWaitMs("source", nowMs = 100_000L))
        assertFalse(pacer.shouldSkip("source", nowMs = 181_000L, lastLoadedAtMs = 0L))

        pacer.noteSuccess("source")
        assertEquals(0L, pacer.waitMs("source", nowMs = 100_000L))
    }

    @Test
    fun rateLimitBackoffIsClampedToTheConfiguredCeiling() {
        val pacer = RefreshPacer(minIntervalMs = 60_000L, maxBackoffMs = 300_000L)
        pacer.noteRateLimited("source", nowMs = 0L, retryAfterMs = 1L)
        assertEquals(5_000L, pacer.waitMs("source", nowMs = 0L))
        pacer.noteRateLimited("source", nowMs = 0L, retryAfterMs = 3_600_000L)
        assertEquals(300_000L, pacer.waitMs("source", nowMs = 0L))
    }
}
