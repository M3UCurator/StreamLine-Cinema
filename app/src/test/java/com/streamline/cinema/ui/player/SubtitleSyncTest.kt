@file:OptIn(UnstableApi::class)

package com.streamline.cinema.ui.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.text.Cue
import androidx.media3.common.util.Consumer
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.SubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleSyncTest {

    @Test
    fun extractionModeSelectsProgressiveSubtitlesAndLegacyOnlyWhenDisabled() {
        assertEquals(
            SubtitleSourceMode.PROGRESSIVE_EXTRACTION,
            subtitleSourceMode(parseSubtitlesDuringExtraction = true)
        )
        assertEquals(
            SubtitleSourceMode.SINGLE_SAMPLE,
            subtitleSourceMode(parseSubtitlesDuringExtraction = false)
        )
    }

    @Test
    fun syncOffsetIsClampedAndFormattedWithSign() {
        assertEquals(SUBTITLE_SYNC_LIMIT_MS, clampSubtitleSync(999_000L))
        assertEquals(-SUBTITLE_SYNC_LIMIT_MS, clampSubtitleSync(-999_000L))
        assertEquals(500L, clampSubtitleSync(500L))
        assertEquals("0.0 s", formatSubtitleSync(0L))
        assertEquals("+0.5 s", formatSubtitleSync(500L))
        assertEquals("-1.5 s", formatSubtitleSync(-1_500L))
    }

    @Test
    fun cueTimingShiftsLaterForPositiveOffsetsAndKeepsDuration() {
        val original = CuesWithTiming(emptyList<Cue>(), 2_000_000L, 1_500_000L)
        val shifted = shiftCuesWithTiming(original, 500L)
        assertEquals(2_500_000L, shifted.startTimeUs)
        assertEquals(1_500_000L, shifted.durationUs)
        assertEquals(4_000_000L, shifted.endTimeUs)
        assertEquals(original.cues, shifted.cues)
    }

    @Test
    fun cueTimingShiftsEarlierForNegativeOffsets() {
        val original = CuesWithTiming(emptyList<Cue>(), 2_000_000L, 1_500_000L)
        val shifted = shiftCuesWithTiming(original, -750L)
        assertEquals(1_250_000L, shifted.startTimeUs)
        assertEquals(1_500_000L, shifted.durationUs)
        assertEquals(2_750_000L, shifted.endTimeUs)
    }

    @Test
    fun unknownCueTimingStaysUnknown() {
        val original = CuesWithTiming(emptyList<Cue>(), C.TIME_UNSET, C.TIME_UNSET)
        val shifted = shiftCuesWithTiming(original, 500L)
        assertEquals(C.TIME_UNSET, shifted.startTimeUs)
        assertEquals(C.TIME_UNSET, shifted.durationUs)
    }

    @Test
    fun parserWrapperAppliesTheCurrentOffsetWhenParsing() {
        val timing = SubtitleTiming()
        timing.offsetMs = -250L
        val parser = OffsetSubtitleParser(EmittingParser(), timing)
        val emitted = mutableListOf<CuesWithTiming>()
        parser.parse(
            byteArrayOf(),
            SubtitleParser.OutputOptions.allCues(),
            Consumer { emitted += it }
        )
        val cue = emitted.single()
        assertEquals(750_000L, cue.startTimeUs)
        assertEquals(500_000L, cue.durationUs)
        // Changing the shared holder before the next parse is enough; Media3
        // reads the holder each time it parses an item.
        timing.offsetMs = 250L
        emitted.clear()
        parser.parse(
            byteArrayOf(),
            SubtitleParser.OutputOptions.allCues(),
            Consumer { emitted += it }
        )
        assertTrue(emitted.single().startTimeUs == 1_250_000L)
    }

    private class EmittingParser : SubtitleParser {
        override fun getCueReplacementBehavior(): Int =
            Format.CUE_REPLACEMENT_BEHAVIOR_REPLACE

        override fun parse(
            data: ByteArray,
            offset: Int,
            length: Int,
            outputOptions: SubtitleParser.OutputOptions,
            output: Consumer<CuesWithTiming>
        ) {
            output.accept(CuesWithTiming(emptyList<Cue>(), 1_000_000L, 500_000L))
        }
    }
}
