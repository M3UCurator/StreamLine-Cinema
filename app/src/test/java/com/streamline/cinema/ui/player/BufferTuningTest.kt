package com.streamline.cinema.ui.player

import com.streamline.cinema.data.AppSettings
import com.streamline.cinema.data.BandwidthCap
import com.streamline.cinema.data.BufferTier
import com.streamline.cinema.data.QualityLimit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BufferTuningTest {

    /** BALANCED VOD uses the VOD-tuned window: 15 s / 50 s, 2.5 s start and 5 s re-buffer. */
    @Test
    fun balancedCarriesTheVodTunedDefaultGates() {
        val adaptive = bufferWindow(BufferTier.BALANCED, adaptive = true, lowLatency = true, lowRam = false)
        assertEquals(15_000, adaptive.minBufferMs)
        assertEquals(50_000, adaptive.maxBufferMs)
        assertEquals(2_500, adaptive.bufferForPlaybackMs)
        assertEquals(5_000, adaptive.bufferForPlaybackAfterRebufferMs)
        assertEquals(15_000, adaptive.backBufferMs)
        assertTrue(adaptive.retainBackBufferFromKeyframe)
        assertTrue(adaptive.prioritizeTimeOverSizeThresholds)

        val relaxed = bufferWindow(BufferTier.BALANCED, adaptive = true, lowLatency = false, lowRam = false)
        assertEquals(VOD_TUNED_WINDOW, relaxed)

        val progressive = bufferWindow(BufferTier.BALANCED, adaptive = false, lowLatency = true, lowRam = false)
        assertEquals(VOD_TUNED_WINDOW, progressive)
    }

    /**
     * Live keeps the deeper anti-burst window, a faster start gate and no
     * rewind tail; VOD keeps its own gates and the 15 s keyframe tail.
     */
    @Test
    fun liveKeepsDeeperWindowAndFastStartWhileVodKeepsRewindTail() {
        val vod = bufferWindow(BufferTier.BALANCED, adaptive = true, lowLatency = true, lowRam = false)
        val live = bufferWindow(
            BufferTier.BALANCED,
            adaptive = true,
            lowLatency = true,
            lowRam = false,
            live = true
        )
        assertEquals(LIVE_IPTV_WINDOW, live)
        assertEquals(15_000, live.minBufferMs)
        assertEquals(60_000, live.maxBufferMs)
        assertEquals(1_500, live.bufferForPlaybackMs)
        assertEquals(8_000, live.bufferForPlaybackAfterRebufferMs)
        assertEquals(0, live.backBufferMs)
        assertTrue(!live.retainBackBufferFromKeyframe)
        assertTrue(live.prioritizeTimeOverSizeThresholds)
        // VOD keeps the 15 s keyframe rewind tail that live must not have.
        assertEquals(VOD_BACK_BUFFER_MS, vod.backBufferMs)
        assertTrue(vod.retainBackBufferFromKeyframe)

        assertTrue(live.maxBufferMs > vod.maxBufferMs)
        assertTrue(live.bufferForPlaybackMs < vod.bufferForPlaybackMs)
        // Live waits for a deeper cushion after a stall, so a bursty line does
        // not oscillate into micro-stutters.
        assertTrue(live.bufferForPlaybackAfterRebufferMs > vod.bufferForPlaybackAfterRebufferMs)

        // Fast start off relaxes live, but VOD keeps the VOD-tuned window.
        val relaxedVod = bufferWindow(BufferTier.BALANCED, adaptive = true, lowLatency = false, lowRam = false)
        val relaxedLive = bufferWindow(
            BufferTier.BALANCED,
            adaptive = true,
            lowLatency = false,
            lowRam = false,
            live = true
        )
        assertEquals(VOD_TUNED_WINDOW, relaxedVod)
        assertEquals(15_000, relaxedLive.minBufferMs)
        assertEquals(60_000, relaxedLive.maxBufferMs)
        assertEquals(3_500, relaxedLive.bufferForPlaybackMs)
        assertEquals(8_000, relaxedLive.bufferForPlaybackAfterRebufferMs)
        assertEquals(0, relaxedLive.backBufferMs)
        assertTrue(!relaxedLive.retainBackBufferFromKeyframe)
        assertEquals(VOD_BACK_BUFFER_MS, relaxedVod.backBufferMs)
        assertTrue(relaxedVod.retainBackBufferFromKeyframe)
        assertTrue(relaxedLive.maxBufferMs > relaxedVod.maxBufferMs)
        // Relaxed live trades the 1.5 s zap gate for a 3.5 s start, but still
        // waits longer after a stall and drops the rewind tail.
        assertEquals(3_500, relaxedLive.bufferForPlaybackMs)
        assertTrue(relaxedLive.bufferForPlaybackAfterRebufferMs > relaxedVod.bufferForPlaybackAfterRebufferMs)
        assertTrue(relaxedVod.bufferForPlaybackMs <= relaxedLive.bufferForPlaybackMs)

        // TS .ts live is not adaptive; it gets the live profile, not the VOD window.
        val fileLive = bufferWindow(
            BufferTier.BALANCED,
            adaptive = false,
            lowLatency = true,
            lowRam = false,
            live = true
        )
        assertEquals(LIVE_IPTV_WINDOW, fileLive)
    }

    /** Every live branch drops the rewind tail, including LEAN, low-RAM and TS .ts. */
    @Test
    fun liveDropsTheBackBufferOnEveryBranch() {
        BufferTier.entries.forEach { tier ->
            listOf(true, false).forEach { adaptive ->
                listOf(true, false).forEach { lowLatency ->
                    listOf(true, false).forEach { lowRam ->
                        val window = bufferWindow(tier, adaptive, lowLatency, lowRam, live = true)
                        assertEquals(0, window.backBufferMs)
                        assertTrue(!window.retainBackBufferFromKeyframe)
                    }
                }
            }
        }

        // LEAN live keeps its short window and gates, with no rewind tail.
        val leanLive = bufferWindow(
            BufferTier.LEAN, adaptive = true, lowLatency = true, lowRam = false, live = true
        )
        assertEquals(10_000, leanLive.minBufferMs)
        assertEquals(30_000, leanLive.maxBufferMs)
        assertEquals(2_000, leanLive.bufferForPlaybackMs)
        assertEquals(6_000, leanLive.bufferForPlaybackAfterRebufferMs)
        assertEquals(0, leanLive.backBufferMs)

        // Low-RAM live uses the live profile with the byte budget binding.
        val lowRamLive = bufferWindow(
            BufferTier.BALANCED, adaptive = true, lowLatency = true, lowRam = true, live = true
        )
        assertEquals(15_000, lowRamLive.minBufferMs)
        assertEquals(60_000, lowRamLive.maxBufferMs)
        assertEquals(1_500, lowRamLive.bufferForPlaybackMs)
        assertEquals(8_000, lowRamLive.bufferForPlaybackAfterRebufferMs)
        assertEquals(0, lowRamLive.backBufferMs)
        assertTrue(!lowRamLive.prioritizeTimeOverSizeThresholds)

        // TS .ts live gets the live profile on any tier, even with fast start off.
        BufferTier.entries.forEach { tier ->
            val tsLive = bufferWindow(
                tier, adaptive = false, lowLatency = false, lowRam = false, live = true
            )
            assertEquals(LIVE_IPTV_WINDOW, tsLive)
        }
    }

    /** Progressive files, including the high-capacity pin, get the full headroom. */
    @Test
    fun progressiveWindowsKeepTheRebufferGate() {
        listOf(BufferTier.LEAN, BufferTier.BALANCED, BufferTier.GENEROUS).forEach { tier ->
            val window = bufferWindow(tier, adaptive = false, lowLatency = true, lowRam = false)
            assertTrue(window.bufferForPlaybackMs >= 2_500)
            assertTrue(window.bufferForPlaybackAfterRebufferMs >= 5_000)
        }
        val balanced = bufferWindow(BufferTier.BALANCED, adaptive = false, lowLatency = true, lowRam = false)
        assertEquals(2_500, balanced.bufferForPlaybackMs)
        assertEquals(5_000, balanced.bufferForPlaybackAfterRebufferMs)
    }

    @Test
    fun tiersOrderTheForwardWindow() {
        val lean = bufferWindow(BufferTier.LEAN, adaptive = true, lowLatency = true, lowRam = false)
        val balanced = bufferWindow(BufferTier.BALANCED, adaptive = true, lowLatency = true, lowRam = false)
        val generous = bufferWindow(BufferTier.GENEROUS, adaptive = true, lowLatency = true, lowRam = false)
        assertTrue(lean.maxBufferMs < balanced.maxBufferMs)
        assertTrue(balanced.maxBufferMs < generous.maxBufferMs)
        assertTrue(lean.backBufferMs < balanced.backBufferMs)
        assertTrue(balanced.backBufferMs < generous.backBufferMs)

        val leanFile = bufferWindow(BufferTier.LEAN, adaptive = false, lowLatency = true, lowRam = false)
        val generousFile = bufferWindow(BufferTier.GENEROUS, adaptive = false, lowLatency = true, lowRam = false)
        assertTrue(leanFile.maxBufferMs < generousFile.maxBufferMs)
    }

    @Test
    fun lowRamKeepsAFixedWindowAndBackBuffer() {
        val balanced = bufferWindow(BufferTier.BALANCED, adaptive = true, lowLatency = true, lowRam = true)
        assertEquals(balanced.minBufferMs, balanced.maxBufferMs)
        assertEquals(8_000, balanced.maxBufferMs)
        assertEquals(20_000, balanced.backBufferMs)

        val noLowLatency = bufferWindow(BufferTier.BALANCED, adaptive = true, lowLatency = false, lowRam = true)
        assertEquals(12_000, noLowLatency.maxBufferMs)

        val file = bufferWindow(BufferTier.BALANCED, adaptive = false, lowLatency = true, lowRam = true)
        assertEquals(20_000, file.maxBufferMs)
        assertEquals(40_000, file.backBufferMs)

        BufferTier.entries.forEach { tier ->
            val window = bufferWindow(tier, adaptive = true, lowLatency = true, lowRam = true)
            assertEquals(window.minBufferMs, window.maxBufferMs)
        }
    }

    @Test
    fun nativeCachesFollowTheTierAndKeepTheShippedDefaults() {
        // BALANCED VOD maps to 30 s MPV and 8 s VLC, deeper than the live cache.
        val balanced = nativeCache(BufferTier.BALANCED)
        assertEquals(30, balanced.mpvCacheSeconds)
        assertEquals(8_000, balanced.vlcCachingMs)

        val lean = nativeCache(BufferTier.LEAN)
        val generous = nativeCache(BufferTier.GENEROUS)
        assertTrue(lean.mpvCacheSeconds < balanced.mpvCacheSeconds)
        assertTrue(balanced.mpvCacheSeconds < generous.mpvCacheSeconds)
        assertTrue(lean.vlcCachingMs < balanced.vlcCachingMs)
        assertTrue(balanced.vlcCachingMs < generous.vlcCachingMs)

        assertEquals("30 s MPV · 8 s VLC", describeNativeCache(BufferTier.BALANCED))
        assertEquals("2.5 s VLC", describeNativeCache(BufferTier.LEAN).substringAfter("· "))
    }

    @Test
    fun mpvHlsBitrateCapMapsBandwidthAndQualityLimit() {
        assertNull(mpvHlsBitrateCap(BandwidthCap.AUTO, QualityLimit.OFF))
        // The Amlogic fix adds a 1080p-class ceiling so a 4K stream cannot
        // saturate decoder or network throughput on those TV boxes.
        assertEquals("10000000", mpvHlsBitrateCap(BandwidthCap.AUTO, QualityLimit.OFF, amlogicFix = true))
        assertEquals("5000000", mpvHlsBitrateCap(BandwidthCap.MBPS5, QualityLimit.OFF, amlogicFix = true))
        assertEquals("5000000", mpvHlsBitrateCap(BandwidthCap.AUTO, QualityLimit.Q720, amlogicFix = true))
        assertEquals("10000000", mpvHlsBitrateCap(BandwidthCap.MBPS10, QualityLimit.OFF))
        assertEquals("2000000", mpvHlsBitrateCap(BandwidthCap.AUTO, QualityLimit.Q480))
        assertEquals("5000000", mpvHlsBitrateCap(BandwidthCap.AUTO, QualityLimit.Q720))
        assertEquals("10000000", mpvHlsBitrateCap(BandwidthCap.AUTO, QualityLimit.Q1080))
        assertEquals("20000000", mpvHlsBitrateCap(BandwidthCap.AUTO, QualityLimit.Q4K))
        // The lower of the two ceilings wins.
        assertEquals("5000000", mpvHlsBitrateCap(BandwidthCap.MBPS20, QualityLimit.Q720))
        assertEquals("2000000", mpvHlsBitrateCap(BandwidthCap.MBPS2, QualityLimit.Q4K))
    }

    @Test
    fun bandwidthTiersAreOrderedAndAutoIsUncapped() {
        assertEquals(0, BandwidthCap.AUTO.bitsPerSecond)
        val capped = BandwidthCap.entries.filter { it.bitsPerSecond > 0 }
        assertEquals(capped.sortedBy { it.bitsPerSecond }, capped)
        assertEquals(BandwidthCap.AUTO, BandwidthCap.from(null))
        assertEquals(BandwidthCap.MBPS10, BandwidthCap.from(BandwidthCap.MBPS10.name))
        assertEquals("AUTO", BandwidthCap.AUTO.display)
        assertEquals("5 MBPS · 720p", BandwidthCap.MBPS5.display)
        assertEquals("20 MBPS · 4K", BandwidthCap.MBPS20.display)
    }

    @Test
    fun weakNetworkPresetSetsAndRestoresEveryKnob() {
        val plain = AppSettings()
        assertTrue(!plain.weakNetworkPreset)

        val weak = plain.withWeakNetworkPreset(true)
        assertEquals(BufferTier.LEAN, weak.bufferTier)
        assertEquals(BandwidthCap.MBPS2, weak.bandwidthCap)
        assertTrue(!weak.lowLatency)
        assertTrue(weak.weakNetworkPreset)
        // The tier carries the preset onto the native caches as well.
        assertEquals(12, nativeCache(weak.bufferTier).mpvCacheSeconds)
        assertEquals(2_500, nativeCache(weak.bufferTier).vlcCachingMs)

        val restored = weak.withWeakNetworkPreset(false)
        assertEquals(BufferTier.BALANCED, restored.bufferTier)
        assertEquals(BandwidthCap.AUTO, restored.bandwidthCap)
        assertTrue(restored.lowLatency)
        assertTrue(!restored.weakNetworkPreset)

        // Changing one knob by hand turns the derived toggle off instead of lying.
        assertTrue(!weak.copy(bufferTier = BufferTier.BALANCED).weakNetworkPreset)
        assertTrue(!weak.copy(bandwidthCap = BandwidthCap.MBPS5).weakNetworkPreset)
        assertTrue(!weak.copy(lowLatency = true).weakNetworkPreset)
    }

    /** The high-capacity switch owns the progressive window, whatever the tier says. */
    @Test
    fun highCapacityPinsTheProgressiveWindow() {
        BufferTier.entries.forEach { tier ->
            val window = bufferWindow(
                tier,
                adaptive = false,
                lowLatency = true,
                lowRam = false,
                highCapacityVod = true
            )
            assertEquals(HIGH_CAPACITY_VOD_WINDOW, window)
        }
        assertEquals(30_000, HIGH_CAPACITY_VOD_WINDOW.minBufferMs)
        assertEquals(90_000, HIGH_CAPACITY_VOD_WINDOW.maxBufferMs)
        assertEquals(2_500, HIGH_CAPACITY_VOD_WINDOW.bufferForPlaybackMs)
        assertEquals(8_000, HIGH_CAPACITY_VOD_WINDOW.bufferForPlaybackAfterRebufferMs)
        assertEquals(30_000, HIGH_CAPACITY_VOD_WINDOW.backBufferMs)
        assertTrue(HIGH_CAPACITY_VOD_WINDOW.retainBackBufferFromKeyframe)

        // Adaptive streams keep their own windows.
        val adaptive = bufferWindow(
            BufferTier.LEAN,
            adaptive = true,
            lowLatency = true,
            lowRam = false,
            highCapacityVod = true
        )
        assertEquals(2_000, adaptive.minBufferMs)

        // Low-RAM boxes take the pin too; their byte budget still caps memory.
        val lowRam = bufferWindow(
            BufferTier.BALANCED,
            adaptive = false,
            lowLatency = true,
            lowRam = true,
            highCapacityVod = true
        )
        assertEquals(HIGH_CAPACITY_VOD_WINDOW, lowRam)
    }

    @Test
    fun vlcTimeCacheIsBoundedByTheByteBudget() {
        val budget = byteBudget(presetBytes = 16L * 1024 * 1024, maxMemoryBytes = 1024L * 1024 * 1024)
        // 16 MiB holds 6.71 s at the 20 Mbps reference, so an 8 s live cache
        // is shortened while a short VOD cache stays untouched.
        assertEquals(6_710, vlcCachingMsForBudget(8_000, budget))
        assertEquals(1_500, vlcCachingMsForBudget(1_500, budget))
        assertEquals(8_000, vlcCachingMsForBudget(8_000, budget = null))
        // A 2 Mbps cap lets the same bytes cover far more time.
        assertEquals(8_000, vlcCachingMsForBudget(8_000, budget, bitrateBps = 2_000_000L))
    }

    @Test
    fun mpvDemuxerCapFollowsCacheSecondsAndRespectsBudget() {
        assertEquals(75_000_000L, mpvDemuxerBytes(30))
        assertEquals(25_000_000L, mpvDemuxerBytes(10))
        assertEquals(10_000_000L, mpvDemuxerBytes(4))
        assertTrue(mpvDemuxerBytes(30) > mpvDemuxerBytes(20))
        assertTrue(
            "high-capacity 30 s cache must exceed the old fixed 32 MiB cap",
            mpvDemuxerBytes(30) > 32L * 1024 * 1024
        )
        val budget = byteBudget(presetBytes = 16L * 1024 * 1024, maxMemoryBytes = 1024L * 1024 * 1024)
        assertEquals(budget.effectiveBytes, mpvDemuxerBytes(30, budget))
    }

    @Test
    fun mpvBackBufferKeepsFifteenSecondsWithinHalfTheCache() {
        // 30 s forward holds a 15 s tail; a 12 s forward cache caps the tail at 6 s.
        assertEquals(37_500_000L, mpvBackBufferBytes(30, VOD_BACK_BUFFER_MS))
        assertEquals(15_000_000L, mpvBackBufferBytes(12, VOD_BACK_BUFFER_MS))
        val budget = byteBudget(presetBytes = 16L * 1024 * 1024, maxMemoryBytes = 1024L * 1024 * 1024)
        assertEquals(8L * 1024 * 1024, mpvBackBufferBytes(30, VOD_BACK_BUFFER_MS, budget))
    }

    @Test
    fun highCapacityDeepensTheNativeCaches() {
        val cache = nativeCache(BufferTier.LEAN, highCapacityVod = true)
        assertEquals(60, cache.mpvCacheSeconds)
        assertEquals(12_000, cache.vlcCachingMs)
        // Without the switch the tier still owns the caches.
        assertEquals(12, nativeCache(BufferTier.LEAN).mpvCacheSeconds)
    }

    @Test
    fun vodNativeCachesAreLongerAndLiveIgnoresHighCapacityVod() {
        val lean = nativeCache(BufferTier.LEAN, live = true)
        val balanced = nativeCache(BufferTier.BALANCED, live = true)
        val generous = nativeCache(BufferTier.GENEROUS, live = true)
        assertEquals(8, lean.mpvCacheSeconds)
        assertEquals(2_000, lean.vlcCachingMs)
        assertEquals(15, balanced.mpvCacheSeconds)
        assertEquals(4_000, balanced.vlcCachingMs)
        assertEquals(25, generous.mpvCacheSeconds)
        assertEquals(8_000, generous.vlcCachingMs)
        BufferTier.entries.forEach { tier ->
            val live = nativeCache(tier, live = true)
            val vod = nativeCache(tier)
            assertTrue(vod.mpvCacheSeconds > live.mpvCacheSeconds)
            assertTrue(vod.vlcCachingMs > live.vlcCachingMs)
        }
        assertEquals(balanced, nativeCache(BufferTier.BALANCED, highCapacityVod = true, live = true))
        assertEquals("15 s MPV · 4 s VLC", describeNativeCache(BufferTier.BALANCED, live = true))
    }

    @Test
    fun backBufferIsTrimmedToWhatTheBudgetRetains() {
        val lowRam = bufferWindow(BufferTier.BALANCED, adaptive = true, lowLatency = true, lowRam = true)
        // 48 MiB fits the 8 s forward window at the 20 Mbps reference with room
        // left for part, but not all, of the 20 s rewind pin.
        val budget = byteBudget(presetBytes = 48L * 1024 * 1024, maxMemoryBytes = 1024L * 1024 * 1024)

        val plan = planBuffer(lowRam, budget, bandwidthCapBps = 0)

        assertEquals(8_000, plan.window.maxBufferMs)
        assertTrue(plan.window.backBufferMs < lowRam.backBufferMs)
        assertTrue(plan.trimmedBackBufferMs > 0)
        assertTrue(!plan.windowExceedsBudget)
        val held = (plan.window.maxBufferMs + plan.window.backBufferMs).toLong() *
            (REFERENCE_BITRATE_BPS / 8_000)
        assertTrue("forward + back must fit the budget", held <= budget.effectiveBytes)
    }

    @Test
    fun aLowBandwidthCapLeavesTheWindowUntouched() {
        val lowRam = bufferWindow(BufferTier.BALANCED, adaptive = true, lowLatency = true, lowRam = true)
        val budget = byteBudget(LOW_RAM_ADAPTIVE_BUFFER_BYTES, maxMemoryBytes = 256L * 1024 * 1024)

        val plan = planBuffer(lowRam, budget, BandwidthCap.MBPS2.bitsPerSecond)

        assertEquals(lowRam, plan.window)
        assertEquals(0, plan.trimmedBackBufferMs)
        assertTrue(!plan.windowExceedsBudget)
    }

    @Test
    fun anOverBudgetWindowIsShortenedAndDropsTheBackBuffer() {
        val pinned = bufferWindow(
            BufferTier.BALANCED,
            adaptive = false,
            lowLatency = true,
            lowRam = true,
            highCapacityVod = true
        )
        val budget = byteBudget(LOW_RAM_ADAPTIVE_BUFFER_BYTES, maxMemoryBytes = 256L * 1024 * 1024)

        val plan = planBuffer(pinned, budget, bandwidthCapBps = 0)

        // 16 MiB at the 20 Mbps reference holds 6.7 s, so the requested 50 s
        // window is never handed to the loader as-is.
        assertTrue(plan.windowExceedsBudget)
        assertEquals(0, plan.window.backBufferMs)
        assertEquals(pinned.backBufferMs, plan.trimmedBackBufferMs)
        assertEquals(6_710, plan.window.minBufferMs)
        assertEquals(6_710, plan.window.maxBufferMs)
        assertEquals(2_500, plan.window.bufferForPlaybackMs)
        // The 8 s gate does not fit the 6.7 s the budget holds, so it is
        // clamped to the same ceiling as the window instead of being rejected
        // by DefaultLoadControl.
        assertEquals(6_710, plan.window.bufferForPlaybackAfterRebufferMs)
        val held = plan.window.maxBufferMs.toLong() * (REFERENCE_BITRATE_BPS / 8_000)
        assertTrue(held <= budget.effectiveBytes)
    }

    @Test
    fun byteCapStarvationClampsTheRebufferGateAtTheMeasuredPeak() {
        // 16 MiB holds 6.71 s at the 20 Mbps reference. A 35 Mbps peak only
        // holds 3.83 s, so the reference gate would be starved by the byte cap.
        val lowRam = bufferWindow(BufferTier.BALANCED, adaptive = true, lowLatency = true, lowRam = true)
        val budget = byteBudget(LOW_RAM_ADAPTIVE_BUFFER_BYTES, maxMemoryBytes = 256L * 1024 * 1024)
        val peak = 35_000_000L
        val referencePlan = planBuffer(lowRam, budget, bandwidthCapBps = 0)
        val peakPlan = planBuffer(lowRam, budget, bandwidthCapBps = 0, peakBitrateBps = peak)
        val capacityMs = budget.effectiveBytes * 8_000L / peak

        assertTrue(
            "the 20 Mbps reference gate must starve at the measured peak",
            referencePlan.window.bufferForPlaybackAfterRebufferMs > capacityMs
        )
        assertEquals(capacityMs.toInt(), peakPlan.window.bufferForPlaybackAfterRebufferMs)
        assertTrue(
            "the clamped rebuffer gate must fit the forward budget",
            peakPlan.window.bufferForPlaybackAfterRebufferMs.toLong() <= capacityMs
        )
        assertTrue(peakPlan.window.bufferForPlaybackMs.toLong() <= capacityMs)
        assertEquals(peak, peakPlan.planningBitrateBps)
        assertEquals(capacityMs, peakPlan.forwardBudgetBytes * 8_000L / peak)
        val held = peakPlan.window.maxBufferMs.toLong() * (peak / 8_000)
        assertTrue(held <= budget.effectiveBytes)
        assertEquals(
            peakPlan.window.bufferForPlaybackAfterRebufferMs,
            reachableGateMs(8_000, peakPlan.forwardBudgetBytes, peak)
        )

        // The progressive budget (24 MiB) has the same failure above 25.17 Mbps.
        val progressiveWindow = bufferWindow(
            BufferTier.BALANCED, adaptive = false, lowLatency = true, lowRam = true
        )
        val progressiveBudget = byteBudget(
            LOW_RAM_PROGRESSIVE_BUFFER_BYTES, maxMemoryBytes = 256L * 1024 * 1024
        )
        val progressivePeak = 30_000_000L
        val progressiveReference = planBuffer(progressiveWindow, progressiveBudget, bandwidthCapBps = 0)
        val progressivePlan = planBuffer(
            progressiveWindow, progressiveBudget, bandwidthCapBps = 0, peakBitrateBps = progressivePeak
        )
        val progressiveCapacityMs = progressiveBudget.effectiveBytes * 8_000L / progressivePeak
        assertTrue(
            progressiveReference.window.bufferForPlaybackAfterRebufferMs > progressiveCapacityMs
        )
        assertTrue(
            progressivePlan.window.bufferForPlaybackAfterRebufferMs.toLong() <= progressiveCapacityMs
        )
        val progressiveHeld = progressivePlan.window.maxBufferMs.toLong() * (progressivePeak / 8_000)
        assertTrue(progressiveHeld <= progressiveBudget.effectiveBytes)
    }

    @Test
    fun unbudgetedDevicesKeepTheirWindow() {
        val window = bufferWindow(BufferTier.GENEROUS, adaptive = false, lowLatency = false, lowRam = false)
        val plan = planBuffer(window, budget = null, bandwidthCapBps = 0)
        assertEquals(window, plan.window)
        assertEquals(0, plan.trimmedBackBufferMs)
        assertTrue(!plan.windowExceedsBudget)
    }

    @Test
    fun everyPlannedWindowFitsOrReportsThatItCannot() {
        BufferTier.entries.forEach { tier ->
            listOf(true, false).forEach { adaptive ->
                listOf(true, false).forEach { lowRam ->
                    listOf(BandwidthCap.AUTO, BandwidthCap.MBPS2, BandwidthCap.MBPS20).forEach { cap ->
                        val window = bufferWindow(
                            tier,
                            adaptive = adaptive,
                            lowLatency = true,
                            lowRam = lowRam
                        )
                        val budget = if (lowRam) {
                            byteBudget(
                                if (adaptive) LOW_RAM_ADAPTIVE_BUFFER_BYTES
                                else LOW_RAM_PROGRESSIVE_BUFFER_BYTES,
                                maxMemoryBytes = 256L * 1024 * 1024
                            )
                        } else null
                        val plan = planBuffer(window, budget, cap.bitsPerSecond)
                        if (budget == null) {
                            assertEquals(window, plan.window)
                            return@forEach
                        }
                        val bitrate = cap.bitsPerSecond.takeIf { it > 0 }?.toLong()
                            ?: REFERENCE_BITRATE_BPS
                        val held = (plan.window.maxBufferMs + plan.window.backBufferMs).toLong() *
                            (bitrate / 8_000)
                        if (plan.windowExceedsBudget) {
                            assertEquals(0, plan.window.backBufferMs)
                        }
                        // Whether the window was trimmed or shortened, what the
                        // loader receives must fit the budget it is given.
                        assertTrue(held <= budget.effectiveBytes)
                    }
                }
            }
        }
    }

    /** Every window DefaultLoadControl receives must be internally consistent. */
    @Test
    fun everyPresetSatisfiesTheLoadControlConstraints() {
        BufferTier.entries.forEach { tier ->
            listOf(
                bufferWindow(tier, adaptive = true, lowLatency = false, lowRam = false),
                bufferWindow(tier, adaptive = true, lowLatency = true, lowRam = false),
                bufferWindow(tier, adaptive = true, lowLatency = true, lowRam = false, live = true),
                bufferWindow(tier, adaptive = false, lowLatency = true, lowRam = false, live = true),
                bufferWindow(tier, adaptive = true, lowLatency = true, lowRam = true, live = true),
                bufferWindow(tier, adaptive = false, lowLatency = true, lowRam = true, live = true),
                bufferWindow(tier, adaptive = false, lowLatency = true, lowRam = false),
                bufferWindow(tier, adaptive = true, lowLatency = true, lowRam = true),
                bufferWindow(
                    tier,
                    adaptive = false,
                    lowLatency = false,
                    lowRam = true,
                    highCapacityVod = true
                )
            ).forEach { window ->
                assertTrue(window.minBufferMs >= window.bufferForPlaybackMs)
                assertTrue(window.minBufferMs >= window.bufferForPlaybackAfterRebufferMs)
                assertTrue(window.maxBufferMs >= window.minBufferMs)
                assertTrue(window.backBufferMs >= 0)
            }
        }
    }

    @Test
    fun lowRamPresetsAreBoundedByTheHeapShare() {
        // The byte presets stay at their shipped values; the resolver only ever
        // lowers them, and never to zero (Media3 reads <=0 as "unbounded").
        assertEquals(16L * 1024 * 1024, LOW_RAM_ADAPTIVE_BUFFER_BYTES)
        assertEquals(24L * 1024 * 1024, LOW_RAM_PROGRESSIVE_BUFFER_BYTES)
        listOf(LOW_RAM_ADAPTIVE_BUFFER_BYTES, LOW_RAM_PROGRESSIVE_BUFFER_BYTES).forEach { preset ->
            assertTrue(preset > 0)
            val budget = byteBudget(preset, maxMemoryBytes = 256L * 1024 * 1024)
            assertTrue(budget.effectiveBytes in 1..(16L * 1024 * 1024))
            assertEquals(preset > 16L * 1024 * 1024, budget.clamped)
        }
    }

    @Test
    fun byteBudgetHonoursAPresetThatFitsTheHeapShare() {
        val budget = byteBudget(presetBytes = 24L * 1024 * 1024, maxMemoryBytes = 1024L * 1024 * 1024)
        assertEquals(24L * 1024 * 1024, budget.effectiveBytes)
        assertEquals(64L * 1024 * 1024, budget.heapLimitBytes)
        assertTrue(!budget.clamped)
        assertEquals(
            "24.0 MiB preset (heap 1024.0 MiB)",
            describeByteBudget(budget)
        )
    }

    @Test
    fun byteBudgetClampsAPresetAboveASixteenthOfTheHeap() {
        // A 256 MiB heap allows 16 MiB; the 24 MiB progressive preset asks for more.
        val budget = byteBudget(presetBytes = 24L * 1024 * 1024, maxMemoryBytes = 256L * 1024 * 1024)
        assertEquals(16L * 1024 * 1024, budget.effectiveBytes)
        assertEquals(24L * 1024 * 1024, budget.presetBytes)
        assertTrue(budget.clamped)
        assertEquals(
            "24.0 MiB preset clamped to 16.0 MiB (heap 256.0 MiB)",
            describeByteBudget(budget)
        )
    }

    @Test
    fun byteBudgetEqualityIsNotAClampAndTinyHeapsKeepASliver() {
        val exact = byteBudget(presetBytes = 16L * 1024 * 1024, maxMemoryBytes = 256L * 1024 * 1024)
        assertEquals(16L * 1024 * 1024, exact.effectiveBytes)
        assertTrue(!exact.clamped)

        // A very small heap must not yield a zero or negative budget: Media3
        // reads a non-positive target as "unbounded" and would lift the cap.
        val tiny = byteBudget(presetBytes = 16L * 1024 * 1024, maxMemoryBytes = 8L * 1024 * 1024)
        assertEquals(512L * 1024, tiny.effectiveBytes)
        assertTrue(tiny.effectiveBytes > 0)
        assertTrue(tiny.clamped)

        val zeroHeap = byteBudget(presetBytes = 16L * 1024 * 1024, maxMemoryBytes = 0L)
        assertTrue(zeroHeap.effectiveBytes > 0)
    }
}
