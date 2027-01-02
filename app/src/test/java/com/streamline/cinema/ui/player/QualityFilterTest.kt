package com.streamline.cinema.ui.player

import com.streamline.cinema.data.AppSettings
import com.streamline.cinema.data.BandwidthCap
import com.streamline.cinema.data.DecoderType
import com.streamline.cinema.data.PlaybackOption
import com.streamline.cinema.data.QualityLimit
import com.streamline.cinema.data.SourceSizeLimit
import com.streamline.cinema.data.StreamMeta
import com.streamline.cinema.data.StreamQualityPreset
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QualityFilterTest {

    private fun option(name: String) = PlaybackOption(name = name, url = "https://example.test/$name")

    private fun sized(name: String, size: String) = PlaybackOption(
        name = name,
        url = "https://example.test/$name",
        meta = StreamMeta(size = size)
    )

    @Test
    fun detectsQualityTokensInSourceLabels() {
        assertEquals("4K", qualityOf(option("Movie 2160p HEVC")))
        assertEquals("4K", qualityOf(option("Movie 4K")))
        assertEquals("8K", qualityOf(option("Movie 4320p")))
        assertEquals("1080p", qualityOf(option("Movie 1080p")))
        assertNull(qualityOf(option("Movie")))
    }

    @Test
    fun fourKSettingKeepsFourKAndDropsAboveOnly() {
        val sources = listOf(
            option("Movie 8K"),
            option("Movie 4K"),
            option("Movie 1440p"),
            option("Movie 1080p"),
            option("Movie 720p"),
            option("Movie 480p")
        )
        val kept = excludeHighQualitySources(sources, QualityLimit.Q4K).map { it.name }
        assertEquals(
            listOf("Movie 4K", "Movie 1440p", "Movie 1080p", "Movie 720p", "Movie 480p"),
            kept
        )
    }

    @Test
    fun oneHundredEightySettingKeeps1080pAndDropsAbove() {
        val sources = listOf(
            option("Movie 4K"),
            option("Movie 1440p"),
            option("Movie 1080p"),
            option("Movie 720p"),
            option("Movie 480p")
        )
        val kept = excludeHighQualitySources(sources, QualityLimit.Q1080).map { it.name }
        assertEquals(listOf("Movie 1080p", "Movie 720p", "Movie 480p"), kept)
    }

    @Test
    fun untaggedSourcesSurviveEverySetting() {
        val sources = listOf(option("Auto"), option("Provider stream"), option("Movie 720p"))
        val kept = excludeHighQualitySources(sources, QualityLimit.Q480).map { it.name }
        assertEquals(listOf("Auto", "Provider stream"), kept)
    }

    @Test
    fun offKeepsEverySource() {
        val sources = listOf(option("Movie 8K"), option("Movie 4K"), option("Movie 720p"))
        assertEquals(sources, excludeHighQualitySources(sources, QualityLimit.OFF))
    }

    @Test
    fun fallsBackToTheFullListWhenNothingIsBelowTheCutoff() {
        val sources = listOf(option("Movie 8K"), option("Movie 4320p HEVC"))
        assertEquals(sources, excludeHighQualitySources(sources, QualityLimit.Q4K))
    }

    @Test
    fun cutoffBoundariesAreExclusive() {
        assertEquals(false, QualityLimit.Q4K.excludes(2160))
        assertEquals(true, QualityLimit.Q4K.excludes(4320))
        assertEquals(false, QualityLimit.Q1080.excludes(1080))
        assertEquals(true, QualityLimit.Q1080.excludes(1440))
        assertEquals(false, QualityLimit.Q1080.excludes(720))
        assertEquals(false, QualityLimit.OFF.excludes(4320))
    }

    @Test
    fun parsesStatedFileSizesToBytes() {
        assertEquals(39_200_000_000L, sourceSizeBytes(sized("Remux", "39.2 GB")))
        assertEquals(700_000_000L, sourceSizeBytes(sized("Small", "700 MB")))
        assertEquals(1_500_000_000_000L, sourceSizeBytes(sized("Huge", "1.5 TB")))
        assertEquals(0L, sourceSizeBytes(option("Movie 1080p")))
    }

    @Test
    fun sizeCapKeepsTheCapAndEverythingBelowIt() {
        val sources = listOf(
            sized("Remux 4K", "62.0 GB"),
            sized("1080p WEB", "8.0 GB"),
            sized("720p WEB", "2.5 GB"),
            option("Unknown size")
        )
        val kept = excludeOversizedSources(sources, SourceSizeLimit.GB8).map { it.name }
        assertEquals(listOf("1080p WEB", "720p WEB", "Unknown size"), kept)
    }

    @Test
    fun sizeCapIsOffByDefault() {
        val sources = listOf(sized("Remux 4K", "62.0 GB"), sized("720p WEB", "2.5 GB"))
        assertEquals(sources, excludeOversizedSources(sources, SourceSizeLimit.OFF))
    }

    @Test
    fun sizeCapFallsBackToTheFullListWhenEverythingIsTooLarge() {
        val sources = listOf(sized("Remux 4K", "62.0 GB"), sized("1080p REMUX", "30.0 GB"))
        assertEquals(sources, excludeOversizedSources(sources, SourceSizeLimit.GB4))
    }

    @Test
    fun sizeCapDropsOversizedAddonsWhenAnotherSourceExists() {
        val sources = listOf(sized("Remux 4K", "62.0 GB"), sized("1080p REMUX", "30.0 GB"))
        assertEquals(
            emptyList<PlaybackOption>(),
            excludeOversizedSources(sources, SourceSizeLimit.GB4, fallbackWhenEmpty = false)
        )
    }

    @Test
    fun sizeBoundariesAreExclusive() {
        assertEquals(false, SourceSizeLimit.GB2.excludes(2_000_000_000L))
        assertEquals(true, SourceSizeLimit.GB2.excludes(2_000_000_001L))
        assertEquals(false, SourceSizeLimit.GB8.excludes(8_000_000_000L))
        assertEquals(true, SourceSizeLimit.GB8.excludes(8_000_000_001L))
        assertEquals(false, SourceSizeLimit.OFF.excludes(62_000_000_000L))
    }

    @Test
    fun videoTrackLabelShowsSizeBitrateAndFps() {
        assertEquals(
            "1920×1080 · 3.50 Mbps · 24fps",
            videoTrackLabel(1920, 1080, 3_500_000, 24f)
        )
        assertEquals("1280×720 · 750 kbps", videoTrackLabel(1280, 720, 750_000, 0f))
        assertEquals("480p · 1.00 Mbps", videoTrackLabel(0, 480, 1_000_000, 0f))
        assertEquals("Video · Unknown bitrate", videoTrackLabel(0, 0, 0, 0f))
    }

    @Test
    fun qualityPresetsCycleInOrderAndExposeTheirCaps() {
        assertEquals(StreamQualityPreset.FHD, StreamQualityPreset.AUTO.next())
        assertEquals(StreamQualityPreset.HD, StreamQualityPreset.FHD.next())
        assertEquals(StreamQualityPreset.SD, StreamQualityPreset.HD.next())
        assertEquals(StreamQualityPreset.AUTO, StreamQualityPreset.SD.next())

        assertEquals(Int.MAX_VALUE, StreamQualityPreset.AUTO.maxWidth)
        assertEquals(Int.MAX_VALUE, StreamQualityPreset.AUTO.maxHeight)
        assertEquals(Int.MAX_VALUE, StreamQualityPreset.AUTO.maxBitrate)
        assertEquals(1920, StreamQualityPreset.FHD.maxWidth)
        assertEquals(1080, StreamQualityPreset.FHD.maxHeight)
        assertEquals(1280, StreamQualityPreset.HD.maxWidth)
        assertEquals(720, StreamQualityPreset.HD.maxHeight)
        assertEquals(854, StreamQualityPreset.SD.maxWidth)
        assertEquals(480, StreamQualityPreset.SD.maxHeight)
    }

    @Test
    fun availablePresetsFollowTheStreamLadder() {
        assertEquals(listOf(StreamQualityPreset.AUTO), availableQualityPresets(emptyList()))
        assertEquals(
            listOf(StreamQualityPreset.AUTO, StreamQualityPreset.FHD),
            availableQualityPresets(listOf(1080))
        )
        assertEquals(
            listOf(
                StreamQualityPreset.AUTO,
                StreamQualityPreset.FHD,
                StreamQualityPreset.HD,
                StreamQualityPreset.SD
            ),
            availableQualityPresets(listOf(1080, 720, 480))
        )
        assertEquals(
            listOf(StreamQualityPreset.AUTO, StreamQualityPreset.FHD, StreamQualityPreset.SD),
            availableQualityPresets(listOf(1440, 480))
        )
        assertEquals(
            listOf(StreamQualityPreset.AUTO, StreamQualityPreset.SD),
            availableQualityPresets(listOf(576))
        )
    }

    @Test
    fun qualityCeilingRemovesPresetsAboveTheConfiguredLimit() {
        val heights = listOf(1080, 720, 480)
        assertEquals(
            listOf(
                StreamQualityPreset.AUTO,
                StreamQualityPreset.FHD,
                StreamQualityPreset.HD,
                StreamQualityPreset.SD
            ),
            availableQualityPresets(heights, QualityLimit.OFF)
        )
        assertEquals(
            listOf(StreamQualityPreset.AUTO, StreamQualityPreset.HD, StreamQualityPreset.SD),
            availableQualityPresets(heights, QualityLimit.Q720)
        )
        assertEquals(
            listOf(StreamQualityPreset.AUTO, StreamQualityPreset.SD),
            availableQualityPresets(heights, QualityLimit.Q480)
        )
    }

    @Test
    fun nextQualityPresetSkipsMissingPresetsAndWraps() {
        val available = listOf(
            StreamQualityPreset.AUTO,
            StreamQualityPreset.HD,
            StreamQualityPreset.SD
        )
        assertEquals(StreamQualityPreset.HD, nextQualityPreset(available, StreamQualityPreset.AUTO))
        assertEquals(StreamQualityPreset.SD, nextQualityPreset(available, StreamQualityPreset.HD))
        assertEquals(StreamQualityPreset.AUTO, nextQualityPreset(available, StreamQualityPreset.SD))
        // A preset missing from this stream's ladder falls back to the first entry.
        assertEquals(StreamQualityPreset.AUTO, nextQualityPreset(available, StreamQualityPreset.FHD))
        assertEquals(StreamQualityPreset.AUTO, nextQualityPreset(emptyList(), StreamQualityPreset.HD))
    }

    @Test
    fun effectivePresetFallsBackToAutoWhenTheStreamDoesNotOfferTheSavedChoice() {
        val available = listOf(
            StreamQualityPreset.AUTO,
            StreamQualityPreset.HD,
            StreamQualityPreset.SD
        )
        // A saved FHD is not offered here, so AUTO runs without losing the choice.
        assertEquals(StreamQualityPreset.AUTO, effectiveQualityPreset(StreamQualityPreset.FHD, available))
        assertEquals(StreamQualityPreset.HD, effectiveQualityPreset(StreamQualityPreset.HD, available))
        assertEquals(
            StreamQualityPreset.AUTO,
            effectiveQualityPreset(StreamQualityPreset.SD, listOf(StreamQualityPreset.AUTO, StreamQualityPreset.FHD))
        )
        assertEquals(StreamQualityPreset.AUTO, effectiveQualityPreset(StreamQualityPreset.AUTO, available))
    }

    @Test
    fun selectedStreamLimitKeepsThePillOnThePresetCycle() {
        // A selected stream limit keeps changing stream quality even on a VOD
        // title with several sources.
        assertEquals(
            QualityPillAction.CYCLE_PRESET,
            qualityPillAction(
                isLive = false,
                sourceChoiceCount = 3,
                presetSupported = true,
                presetSelected = true
            )
        )
        // With no limit selected, a multi-source VOD title cycles source quality.
        assertEquals(
            QualityPillAction.CYCLE_SOURCE,
            qualityPillAction(
                isLive = false,
                sourceChoiceCount = 3,
                presetSupported = true,
                presetSelected = false
            )
        )
        // Live and single-source adaptive streams cycle presets.
        assertEquals(
            QualityPillAction.CYCLE_PRESET,
            qualityPillAction(
                isLive = true,
                sourceChoiceCount = 0,
                presetSupported = true,
                presetSelected = false
            )
        )
        assertEquals(
            QualityPillAction.CYCLE_PRESET,
            qualityPillAction(
                isLive = false,
                sourceChoiceCount = 1,
                presetSupported = true,
                presetSelected = false
            )
        )
        // Nothing to change: do not open an empty quality panel.
        assertEquals(
            QualityPillAction.NONE,
            qualityPillAction(
                isLive = false,
                sourceChoiceCount = 0,
                presetSupported = false,
                presetSelected = false
            )
        )
    }

    @Test
    fun presetCycleUnderAStreamLimitSkipsExcludedPresetsAndWraps() {
        val choices = availableQualityPresets(listOf(1080, 720, 480), QualityLimit.Q720)
        assertEquals(
            listOf(StreamQualityPreset.AUTO, StreamQualityPreset.HD, StreamQualityPreset.SD),
            choices
        )
        assertEquals(StreamQualityPreset.HD, nextQualityPreset(choices, StreamQualityPreset.AUTO))
        assertEquals(StreamQualityPreset.SD, nextQualityPreset(choices, StreamQualityPreset.HD))
        assertEquals(StreamQualityPreset.AUTO, nextQualityPreset(choices, StreamQualityPreset.SD))
        // A stale preset above the selected limit restarts from the top.
        assertEquals(StreamQualityPreset.AUTO, nextQualityPreset(choices, StreamQualityPreset.FHD))
        // Choosing a preset within the limit still applies its own cap.
        val profile = playbackProfile(
            settings = AppSettings(qualityLimit = QualityLimit.Q720, abrEnabled = true),
            decoder = DecoderType.AUTO,
            adaptive = true,
            lowRam = false,
            maxMemoryBytes = 4L * 1024 * 1024 * 1024,
            totalRamBytes = 8L * 1024 * 1024 * 1024
        )
        assertEquals(
            VideoCeiling(1280, 720, Int.MAX_VALUE, forceHighest = false),
            effectiveVideoCeiling(StreamQualityPreset.HD, profile)
        )
        assertEquals(
            VideoCeiling(854, 480, Int.MAX_VALUE, forceHighest = false),
            effectiveVideoCeiling(StreamQualityPreset.SD, profile)
        )
        assertEquals(
            VideoCeiling(1920, 720, Int.MAX_VALUE, forceHighest = false),
            effectiveVideoCeiling(StreamQualityPreset.AUTO, profile)
        )
    }

    @Test
    fun nativeEnginePresetsOfferTheFullLadderUnderTheConfiguredLimit() {
        assertEquals(
            listOf(
                StreamQualityPreset.AUTO,
                StreamQualityPreset.FHD,
                StreamQualityPreset.HD,
                StreamQualityPreset.SD
            ),
            nativeQualityPresets(QualityLimit.OFF)
        )
        assertEquals(
            listOf(
                StreamQualityPreset.AUTO,
                StreamQualityPreset.FHD,
                StreamQualityPreset.HD,
                StreamQualityPreset.SD
            ),
            nativeQualityPresets(QualityLimit.Q1080)
        )
        assertEquals(
            listOf(StreamQualityPreset.AUTO, StreamQualityPreset.HD, StreamQualityPreset.SD),
            nativeQualityPresets(QualityLimit.Q720)
        )
        assertEquals(
            listOf(StreamQualityPreset.AUTO, StreamQualityPreset.SD),
            nativeQualityPresets(QualityLimit.Q480)
        )
    }

    @Test
    fun nativeEngineCapsCombinePresetWithProfileLimits() {
        val open = playbackProfile(
            settings = AppSettings(abrEnabled = true),
            decoder = DecoderType.AUTO,
            adaptive = true,
            lowRam = false,
            maxMemoryBytes = 4L * 1024 * 1024 * 1024,
            totalRamBytes = 8L * 1024 * 1024 * 1024
        )
        assertEquals(
            ResolutionCap(7680, 4320),
            nativeVlcResolution(open, StreamQualityPreset.AUTO)
        )
        assertEquals(
            ResolutionCap(1920, 1080),
            nativeVlcResolution(open, StreamQualityPreset.FHD)
        )
        assertEquals(
            ResolutionCap(1280, 720),
            nativeVlcResolution(open, StreamQualityPreset.HD)
        )
        assertEquals(
            ResolutionCap(854, 480),
            nativeVlcResolution(open, StreamQualityPreset.SD)
        )
        assertNull(nativeMpvHlsBitrate(open, StreamQualityPreset.AUTO))
        assertEquals("10000000", nativeMpvHlsBitrate(open, StreamQualityPreset.FHD))
        assertEquals("5000000", nativeMpvHlsBitrate(open, StreamQualityPreset.HD))
        assertEquals("2000000", nativeMpvHlsBitrate(open, StreamQualityPreset.SD))
        assertEquals(
            "10000000",
            nativeMpvHlsBitrate(open.copy(amlogicFix = true), StreamQualityPreset.FHD)
        )
        assertEquals(
            "2000000",
            nativeMpvHlsBitrate(open.copy(amlogicFix = true), StreamQualityPreset.SD)
        )

        val capped = playbackProfile(
            settings = AppSettings(
                qualityLimit = QualityLimit.Q720,
                bandwidthCap = BandwidthCap.MBPS10,
                abrEnabled = true
            ),
            decoder = DecoderType.AUTO,
            adaptive = true,
            lowRam = false,
            maxMemoryBytes = 4L * 1024 * 1024 * 1024,
            totalRamBytes = 8L * 1024 * 1024 * 1024
        )
        assertEquals(
            ResolutionCap(1920, 720),
            nativeVlcResolution(capped, StreamQualityPreset.AUTO)
        )
        assertEquals(
            ResolutionCap(1920, 720),
            nativeVlcResolution(capped, StreamQualityPreset.FHD)
        )
        assertEquals(
            ResolutionCap(854, 480),
            nativeVlcResolution(capped, StreamQualityPreset.SD)
        )
        assertEquals("5000000", nativeMpvHlsBitrate(capped, StreamQualityPreset.AUTO))
        assertEquals("5000000", nativeMpvHlsBitrate(capped, StreamQualityPreset.FHD))
        assertEquals("5000000", nativeMpvHlsBitrate(capped, StreamQualityPreset.HD))
        assertEquals("2000000", nativeMpvHlsBitrate(capped, StreamQualityPreset.SD))
    }

    @Test
    fun selectedQualityPresetIsStoredInSettingsAndSurvivesJson() {
        val saved = AppSettings(streamQualityPreset = StreamQualityPreset.HD)
        assertEquals(StreamQualityPreset.HD, AppSettings.fromJson(saved.toJson()).streamQualityPreset)
        assertEquals(
            StreamQualityPreset.AUTO,
            AppSettings.fromJson(JSONObject()).streamQualityPreset
        )
    }

    @Test
    fun antiBurstGuardStaysOnTheSelectedQualityTarget() {
        val profile = playbackProfile(
            settings = AppSettings(),
            decoder = DecoderType.AUTO,
            adaptive = true,
            lowRam = false
        )
        // AUTO lets the live guard cap to the measured line rate.
        assertEquals(
            1_400_000,
            effectiveVideoCeiling(
                StreamQualityPreset.AUTO,
                profile,
                antiBurstCapBps = 1_400_000
            ).maxBitrate
        )
        // A fixed OSD preset protects its own target bitrate from the guard.
        assertEquals(
            10_000_000,
            effectiveVideoCeiling(
                StreamQualityPreset.FHD,
                profile,
                antiBurstCapBps = 1_400_000
            ).maxBitrate
        )
        assertEquals(
            5_000_000,
            effectiveVideoCeiling(
                StreamQualityPreset.HD,
                profile,
                antiBurstCapBps = 1_400_000
            ).maxBitrate
        )
        assertEquals(
            2_000_000,
            effectiveVideoCeiling(
                StreamQualityPreset.SD,
                profile,
                antiBurstCapBps = 1_400_000
            ).maxBitrate
        )
        // A bandwidth cap lower than the preset still applies.
        assertEquals(
            5_000_000,
            effectiveVideoCeiling(
                StreamQualityPreset.FHD,
                profile.copy(bandwidthCap = BandwidthCap.MBPS5),
                antiBurstCapBps = 1_400_000
            ).maxBitrate
        )
    }

    @Test
    fun effectiveCeilingCombinesPresetSettingsAndDroppedFrameCap() {
        val profile = playbackProfile(
            settings = AppSettings(
                qualityLimit = QualityLimit.Q1080,
                bandwidthCap = BandwidthCap.MBPS5,
                abrEnabled = true
            ),
            decoder = DecoderType.AUTO,
            adaptive = true,
            lowRam = false,
            maxMemoryBytes = 4L * 1024 * 1024 * 1024,
            totalRamBytes = 8L * 1024 * 1024 * 1024
        )
        // AUTO keeps the settings ceiling and lets ABR choose below it.
        assertEquals(
            VideoCeiling(2560, 1080, 5_000_000, forceHighest = false),
            effectiveVideoCeiling(StreamQualityPreset.AUTO, profile)
        )
        // A fixed preset tightens the cap but leaves ABR in control below it.
        assertEquals(
            VideoCeiling(1280, 720, 5_000_000, forceHighest = false),
            effectiveVideoCeiling(StreamQualityPreset.HD, profile)
        )
        assertEquals(
            VideoCeiling(854, 480, 5_000_000, forceHighest = false),
            effectiveVideoCeiling(StreamQualityPreset.SD, profile)
        )
        // A dropped-frame cap still applies under FHD, without disabling ABR.
        assertEquals(
            VideoCeiling(1920, 720, 5_000_000, forceHighest = false),
            effectiveVideoCeiling(StreamQualityPreset.FHD, profile, droppedFrameCapHeight = 720)
        )
        // Only the ABR setting pins the highest supported rendition.
        assertEquals(
            true,
            effectiveVideoCeiling(StreamQualityPreset.AUTO, profile.copy(abr = false)).forceHighest
        )
        assertEquals(
            true,
            effectiveVideoCeiling(StreamQualityPreset.HD, profile.copy(abr = false)).forceHighest
        )
    }
}
