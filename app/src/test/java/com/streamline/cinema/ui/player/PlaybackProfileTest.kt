package com.streamline.cinema.ui.player

import com.streamline.cinema.data.AppSettings
import com.streamline.cinema.data.BandwidthCap
import com.streamline.cinema.data.BufferTier
import com.streamline.cinema.data.DecoderType
import com.streamline.cinema.data.PlaybackEngine
import com.streamline.cinema.data.QualityLimit
import com.streamline.cinema.data.StreamQualityPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackProfileTest {

    private val settings = AppSettings()
    private val headers = mapOf("Referer" to "https://example.test/watch")

    // Explicit heap and total RAM: the test JVM's own values vary by machine,
    // and a small one would switch the tight-RAM byte cap on unexpectedly.
    private fun profile(
        settings: AppSettings = this.settings,
        engine: PlaybackEngine = settings.playbackEngine,
        decoder: DecoderType = settings.decoderType,
        adaptive: Boolean = true,
        lowRam: Boolean = false,
        headers: Map<String, String> = this.headers,
        maxMemoryBytes: Long = ROOMY_HEAP_BYTES,
        totalRamBytes: Long = ROOMY_TOTAL_RAM_BYTES,
        forceBuiltIn: Boolean = false,
        forceEngine: PlaybackEngine? = null,
        live: Boolean = false
    ) = playbackProfile(
        settings = settings.copy(playbackEngine = engine),
        decoder = decoder,
        adaptive = adaptive,
        lowRam = lowRam,
        headers = headers,
        maxMemoryBytes = maxMemoryBytes,
        totalRamBytes = totalRamBytes,
        forceBuiltIn = forceBuiltIn,
        forceEngine = forceEngine,
        live = live
    )

    private companion object {
        const val ROOMY_HEAP_BYTES = 4L * 1024 * 1024 * 1024
        const val ROOMY_TOTAL_RAM_BYTES = 8L * 1024 * 1024 * 1024
        const val TIGHT_RAM_BYTES = 2L * 1024 * 1024 * 1024
    }

    @Test
    fun bufferSettingsMoveTheRebuildKey() {
        val balanced = profile()
        val lean = profile(settings = settings.copy(bufferTier = BufferTier.LEAN))
        assertNotEquals(balanced.rebuildKey, lean.rebuildKey)
    }

    @Test
    fun liveClassSettingsLeaveTheRebuildKeyAlone() {
        val base = profile()
        val changed = profile(
            settings = settings.copy(
                abrEnabled = !settings.abrEnabled,
                bandwidthCap = BandwidthCap.MBPS10,
                qualityLimit = QualityLimit.Q1080
            )
        )
        assertEquals(base.rebuildKey, changed.rebuildKey)
        assertNotEquals(base.bandwidthCap, changed.bandwidthCap)
    }

    @Test
    fun resolutionCapFollowsTheQualityLimit() {
        // No limit plays the full ladder, up to the 8K sources the labels detect.
        assertEquals(ResolutionCap(7680, 4320), profileWithQuality(QualityLimit.OFF).maxResolution)

        // The selected tier is a ceiling, not a floor: it and everything below
        // it play, so "4K" admits a 2160p rendition and "1080p" a 1080p one.
        assertEquals(ResolutionCap(4096, 2160), profileWithQuality(QualityLimit.Q4K).maxResolution)
        assertEquals(ResolutionCap(2560, 1080), profileWithQuality(QualityLimit.Q1080).maxResolution)
        assertEquals(ResolutionCap(1920, 720), profileWithQuality(QualityLimit.Q720).maxResolution)
        assertEquals(ResolutionCap(854, 480), profileWithQuality(QualityLimit.Q480).maxResolution)
    }

    @Test
    fun resolutionCapRebuildsNativeEnginesButNotMedia3() {
        val media3 = profile(settings = settings.copy(qualityLimit = QualityLimit.Q720))
        // Media3 applies the cap through the running selector, so no rebuild.
        assertEquals(profile().rebuildKey, media3.rebuildKey)

        val vlc = profile(engine = PlaybackEngine.VLC)
        val vlcCapped = profile(
            settings = settings.copy(playbackEngine = PlaybackEngine.VLC, qualityLimit = QualityLimit.Q720)
        )
        assertNotEquals(vlc.rebuildKey, vlcCapped.rebuildKey)

        // MPV maps the quality limit to an approximate HLS bitrate option at
        // construction, so changing the limit rebuilds MPV too.
        val mpv = profile(engine = PlaybackEngine.MPV)
        val mpvCapped = profile(
            settings = settings.copy(playbackEngine = PlaybackEngine.MPV, qualityLimit = QualityLimit.Q720)
        )
        assertNotEquals(mpv.rebuildKey, mpvCapped.rebuildKey)
    }

    @Test
    fun nativeRebuildKeysIgnoreSettingsTheirEngineDoesNotRead() {
        val vlc = profile(engine = PlaybackEngine.VLC)
        val vlcMedia3Only = profile(
            engine = PlaybackEngine.VLC,
            decoder = DecoderType.SW,
            settings = settings.copy(
                playbackEngine = PlaybackEngine.VLC,
                forceStereoDownmix = !settings.forceStereoDownmix,
                normalizeVolume = !settings.normalizeVolume,
                lowLatency = !settings.lowLatency
            )
        )
        assertEquals(vlc.rebuildKey, vlcMedia3Only.rebuildKey)

        // VLC reads the ABR mode at construction, so toggling it rebuilds VLC.
        val vlcOtherAbr = profile(
            settings = settings.copy(
                playbackEngine = PlaybackEngine.VLC,
                abrEnabled = !settings.abrEnabled
            )
        )
        assertNotEquals(vlc.rebuildKey, vlcOtherAbr.rebuildKey)

        val mpv = profile(engine = PlaybackEngine.MPV)
        val mpvIgnoredChanges = profile(
            engine = PlaybackEngine.MPV,
            decoder = DecoderType.SW,
            settings = settings.copy(
                playbackEngine = PlaybackEngine.MPV,
                forceStereoDownmix = !settings.forceStereoDownmix,
                normalizeVolume = !settings.normalizeVolume,
                lowLatency = !settings.lowLatency,
                abrEnabled = !settings.abrEnabled
            )
        )
        assertEquals(mpv.rebuildKey, mpvIgnoredChanges.rebuildKey)

        // MPV's HLS bitrate option is set at construction, so a bandwidth cap
        // or quality limit that changes it rebuilds MPV.
        val mpvCapped = profile(
            settings = settings.copy(
                playbackEngine = PlaybackEngine.MPV,
                bandwidthCap = BandwidthCap.MBPS10
            )
        )
        assertNotEquals(mpv.rebuildKey, mpvCapped.rebuildKey)
        val mpvQuality = profile(
            settings = settings.copy(
                playbackEngine = PlaybackEngine.MPV,
                qualityLimit = QualityLimit.Q720
            )
        )
        assertNotEquals(mpv.rebuildKey, mpvQuality.rebuildKey)

        // The Amlogic fix still reaches Media3, so changing it rebuilds it.
        val media3 = profile()
        val media3OtherAmlogic = profile(
            settings = settings.copy(amlogicFix = !settings.amlogicFix)
        )
        assertNotEquals(media3.rebuildKey, media3OtherAmlogic.rebuildKey)
    }

    @Test
    fun adaptiveAndLiveProfilesResolveTheirOwnNativeCaches() {
        val highCapacity = settings.copy(highCapacityBuffer = true)
        val progressive = playbackProfile(
            settings = highCapacity,
            decoder = settings.decoderType,
            adaptive = false,
            lowRam = false,
            headers = headers,
            maxMemoryBytes = ROOMY_HEAP_BYTES
        )
        val adaptive = playbackProfile(
            settings = highCapacity,
            decoder = settings.decoderType,
            adaptive = true,
            lowRam = false,
            headers = headers,
            maxMemoryBytes = ROOMY_HEAP_BYTES
        )
        val live = playbackProfile(
            settings = highCapacity,
            decoder = settings.decoderType,
            adaptive = true,
            lowRam = false,
            headers = headers,
            maxMemoryBytes = ROOMY_HEAP_BYTES,
            live = true
        )
        // The high-capacity switch only deepens MP4/MKV, not adaptive streams.
        assertEquals(nativeCache(settings.bufferTier, highCapacityVod = true), progressive.native)
        assertEquals(nativeCache(settings.bufferTier), adaptive.native)
        assertEquals(nativeCache(settings.bufferTier, live = true), live.native)
    }

    @Test
    fun segmentRetriesComeFromTheResolver() {
        assertEquals(SEGMENT_RETRIES, profile().segmentRetries)
    }

    private fun profileWithQuality(limit: QualityLimit) =
        profile(settings = settings.copy(qualityLimit = limit))

    @Test
    fun headersRebuildNativeEnginesOnly() {
        val media3 = profile(engine = PlaybackEngine.AUTO)
        val media3OtherHeaders = profile(engine = PlaybackEngine.AUTO, headers = emptyMap())
        assertEquals(media3.rebuildKey, media3OtherHeaders.rebuildKey)

        val vlc = profile(engine = PlaybackEngine.VLC)
        val vlcOtherHeaders = profile(engine = PlaybackEngine.VLC, headers = emptyMap())
        assertNotEquals(vlc.rebuildKey, vlcOtherHeaders.rebuildKey)
    }

    @Test
    fun lowRamResolvesAByteBudgetAndTurnsOffTimePriority() {
        // 256 MiB leaves 16 MiB under the low-RAM divisor, so the adaptive
        // preset is exactly the heap share and the progressive one is clamped.
        val heap = 256L * 1024 * 1024
        val lowRam = profile(lowRam = true, maxMemoryBytes = heap)
        assertTrue(lowRam.memoryBounded)
        val budget = requireNotNull(lowRam.byteBudget)
        assertTrue(budget.effectiveBytes > 0)
        assertEquals(LOW_RAM_ADAPTIVE_BUFFER_BYTES, budget.presetBytes)
        assertEquals(heap / LOW_RAM_HEAP_DIVISOR, budget.effectiveBytes)
        assertEquals(LOW_RAM_HEAP_DIVISOR, budget.heapDivisor)

        val fullRam = profile(lowRam = false)
        assertFalse(fullRam.memoryBounded)
        assertNull(fullRam.byteBudget)
        assertEquals("unbounded (time-prioritised)", describeMemoryBudget(fullRam))
    }

    @Test
    fun tightRamDevicesGetAnExplicit128MiBCapAndRoomyDevicesStayUncapped() {
        // A 1–2 GB box gets the generous explicit cap, not a quarter-heap slice.
        listOf(1L * 1024 * 1024 * 1024, TIGHT_RAM_BYTES).forEach { totalRam ->
            val box = profile(maxMemoryBytes = 512L * 1024 * 1024, totalRamBytes = totalRam)
            val budget = requireNotNull(box.byteBudget)
            assertTrue(box.memoryBounded)
            assertEquals(TIGHT_RAM_BUFFER_BYTES, budget.presetBytes)
            assertEquals(TIGHT_RAM_BUFFER_BYTES, budget.effectiveBytes)
            assertFalse(budget.clamped)
            assertEquals(TIGHT_RAM_HEAP_DIVISOR, budget.heapDivisor)
            assertEquals("128.0 MiB preset (heap 512.0 MiB)", describeByteBudget(budget))
        }

        // A smaller heap on a tight-RAM box still keeps the full 128 MiB cap
        // (half-heap is 192 MiB), so the 30–60 s window is not cut short.
        val smallHeap = requireNotNull(
            profile(maxMemoryBytes = 384L * 1024 * 1024, totalRamBytes = TIGHT_RAM_BYTES).byteBudget
        )
        assertEquals(TIGHT_RAM_BUFFER_BYTES, smallHeap.effectiveBytes)

        // Above 2 GB the byte cap is off: even a small heap adds no cap.
        val roomy = profile(
            maxMemoryBytes = 384L * 1024 * 1024,
            totalRamBytes = TIGHT_RAM_BYTES + 1
        )
        assertFalse(roomy.memoryBounded)
        assertNull(roomy.byteBudget)
        assertEquals("unbounded (time-prioritised)", describeMemoryBudget(roomy))

        // Unknown total RAM (0) is treated as roomy, never as tight.
        assertNull(profile(totalRamBytes = 0L).byteBudget)
    }

    @Test
    fun roomyLiveGetsAHeapAwareByteCapThatKeepsSixtySecondsAtNormalBitrates() {
        // Roomy live: 192 MiB cap (half-heap limit on a 512 MiB heap) while
        // VOD on the same box stays uncapped.
        val live = profile(live = true, maxMemoryBytes = 512L * 1024 * 1024)
        val budget = requireNotNull(live.byteBudget)
        assertEquals(ROOMY_LIVE_BUFFER_BYTES, budget.presetBytes)
        assertEquals(ROOMY_LIVE_BUFFER_BYTES, budget.effectiveBytes)
        assertEquals(ROOMY_LIVE_HEAP_DIVISOR, budget.heapDivisor)
        assertFalse(budget.clamped)
        assertNull(profile(live = false, maxMemoryBytes = 512L * 1024 * 1024).byteBudget)

        // A smaller heap clamps the live cap to half the heap.
        val smallHeap = requireNotNull(
            profile(live = true, maxMemoryBytes = 256L * 1024 * 1024).byteBudget
        )
        assertEquals(128L * 1024 * 1024, smallHeap.effectiveBytes)
        assertTrue(smallHeap.clamped)

        // The 60 s live window fits the cap at the 20 Mbps reference, keeps the
        // byte target and turns time priority off so the target binds.
        val load = loadControlSettings(live)
        assertEquals(60_000, load.maxBufferMs)
        assertEquals(ROOMY_LIVE_BUFFER_BYTES.toInt(), load.targetBufferBytes)
        assertFalse(load.prioritizeTimeOverSizeThresholds)
        assertEquals(0, load.backBufferMs)
        assertTrue(describeMemoryBudget(live).contains("192.0 MiB preset"))

        // A 50 Mbps 4K peak cannot fit 60 s in the cap: the plan shortens the
        // window to the seconds the bytes hold, so the loader stays bounded.
        val peak = 50_000_000L
        val plan = planBuffer(
            live.window,
            budget,
            live.bandwidthCap.bitsPerSecond,
            peakBitrateBps = peak
        )
        assertTrue(plan.windowExceedsBudget)
        val held = plan.window.maxBufferMs.toLong() * (peak / 8_000)
        assertTrue(held <= budget.effectiveBytes)
        assertTrue(plan.window.maxBufferMs < 60_000)

        // Tight-RAM and low-RAM live keep their own smaller caps.
        val tight = requireNotNull(
            profile(live = true, maxMemoryBytes = 512L * 1024 * 1024, totalRamBytes = TIGHT_RAM_BYTES).byteBudget
        )
        assertEquals(TIGHT_RAM_BUFFER_BYTES, tight.effectiveBytes)
        val lowRam = requireNotNull(
            profile(live = true, lowRam = true, maxMemoryBytes = 256L * 1024 * 1024).byteBudget
        )
        assertEquals(LOW_RAM_ADAPTIVE_BUFFER_BYTES, lowRam.effectiveBytes)
    }

    @Test
    fun adaptiveAndProgressiveResolveDifferentBudgets() {
        val adaptive = profile(adaptive = true, lowRam = true)
        val progressive = profile(adaptive = false, lowRam = true)
        assertTrue(
            requireNotNull(progressive.byteBudget).presetBytes >
                requireNotNull(adaptive.byteBudget).presetBytes
        )
        assertNotEquals(adaptive.window, progressive.window)
    }

    @Test
    fun forcedFallbackNamesTheEngineThatRuns() {
        val requested = profile(engine = PlaybackEngine.VLC)
        assertEquals(PlaybackEngine.VLC, requested.engine)

        val fallenBack = profile(engine = PlaybackEngine.VLC, forceBuiltIn = true)
        assertEquals(PlaybackEngine.BUILT_IN, fallenBack.engine)
        // The rebuilt key is the one a built-in start would have used, so a
        // fallback cannot rebuild a second time for the same settings.
        val builtIn = profile(engine = PlaybackEngine.BUILT_IN, forceBuiltIn = true)
        assertEquals(builtIn.rebuildKey, fallenBack.rebuildKey)
    }

    @Test
    fun sourceEngineOverrideNamesTheEngineThatRuns() {
        // A udp channel resolves to VLC while the saved engine stays AUTO.
        val forced = profile(engine = PlaybackEngine.AUTO, forceEngine = PlaybackEngine.VLC)
        assertEquals(PlaybackEngine.VLC, forced.engine)
        // The rebuild key follows the engine that will actually run, so a zap
        // between an HTTP channel and a UDP one rebuilds exactly once.
        assertEquals(profile(engine = PlaybackEngine.VLC).rebuildKey, forced.rebuildKey)

        // The native fallback still wins: a dead VLC must not be forced back.
        val fallenBack = profile(
            engine = PlaybackEngine.AUTO,
            forceBuiltIn = true,
            forceEngine = PlaybackEngine.VLC
        )
        assertEquals(PlaybackEngine.BUILT_IN, fallenBack.engine)
    }

    @Test
    fun decoderLivesInTheRebuildKey() {
        val auto = profile()
        val software = profile(decoder = DecoderType.SW)
        assertNotEquals(auto.rebuildKey, software.rebuildKey)
    }

    @Test
    fun descriptionsCarryTheResolvedWindow() {
        val full = profile(adaptive = true, lowRam = false)
        assertTrue(describeBuffer(full).contains("start"))
        assertTrue(describeNativeCache(full).contains("VLC"))
        assertTrue(describeMemoryBudget(full).startsWith("unbounded"))

        val lowRam = profile(adaptive = true, lowRam = true)
        assertTrue(describeMemoryBudget(lowRam).contains("heap"))
    }

    @Test
    fun builtInPlayerReceivesEveryPlannedBufferAndLoadSetting() {
        // Roomy VOD: the 15–50 s window governs and the byte target is above
        // any buffer Media3 can allocate, with keyframe back buffer retained.
        val roomy = loadControlSettings(profile(adaptive = true))
        assertEquals(15_000, roomy.minBufferMs)
        assertEquals(50_000, roomy.maxBufferMs)
        assertEquals(2_500, roomy.bufferForPlaybackMs)
        assertEquals(5_000, roomy.bufferForPlaybackAfterRebufferMs)
        assertEquals(UNBOUNDED_BUFFER_BYTES, roomy.targetBufferBytes)
        assertEquals(15_000, roomy.backBufferMs)
        assertTrue(roomy.retainBackBufferFromKeyframe)
        assertTrue(roomy.prioritizeTimeOverSizeThresholds)

        // High-capacity MP4/MKV: 30–90 s window and a 30 s keyframe back buffer.
        val highCapacity = loadControlSettings(
            profile(
                settings = settings.copy(highCapacityBuffer = true),
                adaptive = false
            )
        )
        assertEquals(30_000, highCapacity.minBufferMs)
        assertEquals(90_000, highCapacity.maxBufferMs)
        assertEquals(2_500, highCapacity.bufferForPlaybackMs)
        assertEquals(8_000, highCapacity.bufferForPlaybackAfterRebufferMs)
        assertEquals(UNBOUNDED_BUFFER_BYTES, highCapacity.targetBufferBytes)
        assertEquals(30_000, highCapacity.backBufferMs)
        assertTrue(highCapacity.retainBackBufferFromKeyframe)
        assertTrue(highCapacity.prioritizeTimeOverSizeThresholds)

        // Tight-RAM box (2 GB): explicit 128 MiB target, time priority off,
        // and the 15–50 s window fits the budget at 20 Mbps.
        val tight = loadControlSettings(
            profile(
                maxMemoryBytes = 512L * 1024 * 1024,
                totalRamBytes = TIGHT_RAM_BYTES
            )
        )
        assertEquals(15_000, tight.minBufferMs)
        assertEquals(50_000, tight.maxBufferMs)
        assertEquals(2_500, tight.bufferForPlaybackMs)
        assertEquals(5_000, tight.bufferForPlaybackAfterRebufferMs)
        assertEquals(TIGHT_RAM_BUFFER_BYTES.toInt(), tight.targetBufferBytes)
        assertEquals(3_687, tight.backBufferMs)
        assertTrue(tight.retainBackBufferFromKeyframe)
        assertFalse(tight.prioritizeTimeOverSizeThresholds)

        // The same box behind a 2 Mbps cap: 30–60 s and the 15 s tail fit
        // inside 128 MiB, and the cap still applies.
        val tightSlow = loadControlSettings(
            profile(
                settings = settings.copy(bandwidthCap = BandwidthCap.MBPS2),
                maxMemoryBytes = 512L * 1024 * 1024,
                totalRamBytes = TIGHT_RAM_BYTES
            )
        )
        assertEquals(15_000, tightSlow.minBufferMs)
        assertEquals(50_000, tightSlow.maxBufferMs)
        assertEquals(15_000, tightSlow.backBufferMs)
        assertTrue(tightSlow.retainBackBufferFromKeyframe)
        assertEquals(TIGHT_RAM_BUFFER_BYTES.toInt(), tightSlow.targetBufferBytes)
        assertFalse(tightSlow.prioritizeTimeOverSizeThresholds)

        // Low-RAM box: heap-clamped 16 MiB target, time priority off, and a
        // 6.7 s window that fits the target at 20 Mbps.
        val lowRam = loadControlSettings(
            profile(lowRam = true, maxMemoryBytes = 256L * 1024 * 1024)
        )
        assertEquals(16L * 1024 * 1024, lowRam.targetBufferBytes.toLong())
        assertEquals(6_710, lowRam.minBufferMs)
        assertEquals(6_710, lowRam.maxBufferMs)
        assertEquals(3_500, lowRam.bufferForPlaybackMs)
        assertEquals(6_710, lowRam.bufferForPlaybackAfterRebufferMs)
        assertEquals(0, lowRam.backBufferMs)
        assertFalse(lowRam.retainBackBufferFromKeyframe)
        assertFalse(lowRam.prioritizeTimeOverSizeThresholds)
    }

    @Test
    fun everyProfileResolvesLoadControlSettingsMedia3Accepts() {
        BufferTier.entries.forEach { tier ->
            listOf(true, false).forEach { adaptive ->
                listOf(false, true).forEach { lowRam ->
                    listOf(ROOMY_TOTAL_RAM_BYTES, TIGHT_RAM_BYTES).forEach { totalRam ->
                        val profile = playbackProfile(
                            settings = settings.copy(bufferTier = tier),
                            decoder = settings.decoderType,
                            adaptive = adaptive,
                            lowRam = lowRam,
                            maxMemoryBytes = if (lowRam) 256L * 1024 * 1024 else 512L * 1024 * 1024,
                            totalRamBytes = totalRam
                        )
                        val load = loadControlSettings(profile)
                        assertTrue(load.minBufferMs >= load.bufferForPlaybackMs)
                        assertTrue(load.minBufferMs >= load.bufferForPlaybackAfterRebufferMs)
                        assertTrue(load.maxBufferMs >= load.minBufferMs)
                        assertTrue(load.targetBufferBytes > 0)
                        assertTrue(load.backBufferMs >= 0)
                        val budget = profile.byteBudget
                        if (budget == null) {
                            assertEquals(UNBOUNDED_BUFFER_BYTES, load.targetBufferBytes)
                            assertTrue(load.prioritizeTimeOverSizeThresholds)
                        } else {
                            assertEquals(budget.effectiveBytes.toInt(), load.targetBufferBytes)
                            assertFalse(load.prioritizeTimeOverSizeThresholds)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun mpvRebuildKeyCarriesTheWindowBackBuffer() {
        val mpv = profile(engine = PlaybackEngine.MPV)
        val deeperTail = mpv.copy(window = mpv.window.copy(backBufferMs = 30_000))
        assertNotEquals(mpv.rebuildKey, deeperTail.rebuildKey)
    }

    @Test
    fun liveLowRamKeepsTheLiveWindowWhenAbrIsPinned() {
        val live = playbackProfile(
            settings = settings.copy(abrEnabled = true),
            decoder = settings.decoderType,
            adaptive = true,
            lowRam = true,
            maxMemoryBytes = 256L * 1024 * 1024,
            totalRamBytes = ROOMY_TOTAL_RAM_BYTES,
            live = true
        )
        // The low-RAM byte budget binds, and the live gates stay unchanged.
        assertTrue(live.byteBudget != null)
        assertFalse(live.window.prioritizeTimeOverSizeThresholds)
        assertEquals(LIVE_IPTV_WINDOW.minBufferMs, live.window.minBufferMs)
        assertEquals(LIVE_IPTV_WINDOW.maxBufferMs, live.window.maxBufferMs)
        assertEquals(LIVE_IPTV_WINDOW.bufferForPlaybackMs, live.window.bufferForPlaybackMs)
        assertEquals(
            LIVE_IPTV_WINDOW.bufferForPlaybackAfterRebufferMs,
            live.window.bufferForPlaybackAfterRebufferMs
        )
        assertFalse(effectiveVideoCeiling(StreamQualityPreset.AUTO, live).forceHighest)

        // Turning ABR off pins the highest rendition without changing the buffer.
        val pinned = live.copy(abr = false)
        assertTrue(effectiveVideoCeiling(StreamQualityPreset.AUTO, pinned).forceHighest)
        assertEquals(loadControlSettings(live), loadControlSettings(pinned))
    }
}
