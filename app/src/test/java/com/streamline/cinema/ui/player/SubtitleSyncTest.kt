@file:OptIn(UnstableApi::class)

package com.streamline.cinema.ui.player

import android.os.Build
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.text.Cue
import androidx.media3.common.util.Consumer
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

class SubtitleSyncTest {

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

    @Test
    fun ceaCaptionMimeIsRecognized() {
        assertTrue(isCeaCaptionMime(MimeTypes.APPLICATION_CEA608))
        assertTrue(isCeaCaptionMime(MimeTypes.APPLICATION_MP4CEA608))
        assertTrue(isCeaCaptionMime(MimeTypes.APPLICATION_CEA708))
        assertTrue(!isCeaCaptionMime(MimeTypes.APPLICATION_SUBRIP))
        assertTrue(!isCeaCaptionMime(null))
    }

    @Test
    fun zeroBasedCeaCueShiftsByOffset() {
        val original = CuesWithTiming(emptyList<Cue>(), 0L, C.TIME_UNSET)
        val shifted = shiftCuesWithTiming(original, -500L)
        assertEquals(-500_000L, shifted.startTimeUs)
        assertEquals(C.TIME_UNSET, shifted.durationUs)
    }

    @Test
    fun subtitleLabelsMarkClosedCaptionsAndSdh() {
        val cea = Format.Builder()
            .setSampleMimeType(MimeTypes.APPLICATION_CEA608)
            .setAccessibilityChannel(1)
            .build()
        assertEquals("CC", textTrackLabel(cea, 0))

        val sdhVtt = Format.Builder()
            .setSampleMimeType(MimeTypes.TEXT_VTT)
            .setRoleFlags(C.ROLE_FLAG_CAPTION or C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND)
            .build()
        assertEquals("CC · SDH · WebVTT", textTrackLabel(sdhVtt, 0))

        val labelled = Format.Builder()
            .setSampleMimeType(MimeTypes.APPLICATION_MEDIA3_CUES)
            .setCodecs(MimeTypes.APPLICATION_CEA708)
            .setLabel("English SDH")
            .build()
        assertEquals("English SDH · CC", textTrackLabel(labelled, 0))
    }

    @Test
    fun subtitleOffsetKeyFollowsTitleEpisodeAndFile() {
        assertEquals(
            "item:movie-1",
            subtitleOffsetKey("movie-1", 0, 0, "https://example.com/a.mkv", false)
        )
        assertEquals("item:show-7:s2e3", subtitleOffsetKey("show-7", 2, 3, null, false))
        assertEquals(
            "url:https://example.com/movie.mkv",
            subtitleOffsetKey(null, 0, 0, "https://example.com/movie.mkv?token=abc#t=10", false)
        )
        assertEquals(
            null,
            subtitleOffsetKey(null, 0, 0, "https://example.com/live.m3u8", true)
        )
        assertEquals(null, subtitleOffsetKey("  ", 0, 0, null, false))
    }

    @Test
    fun cea608SampleBytesDecodeAndShiftWithOffset() {
        val format = Format.Builder()
            .setSampleMimeType(MimeTypes.APPLICATION_CEA608)
            .setAccessibilityChannel(1)
            .build()
        // Paint-on control code, then "test subtitle" in field 1, channel 1.
        val sample = cea608Packets(
            0x14 to 0x29,
            't'.code to 'e'.code,
            's'.code to 't'.code,
            ' '.code to 's'.code,
            'u'.code to 'b'.code,
            't'.code to 'i'.code,
            't'.code to 'l'.code,
            'e'.code to 0x00
        )

        val raw = parseAll(CeaCaptionParser(format), sample)
        assertEquals(1, raw.size)
        assertEquals(0L, raw.single().startTimeUs)
        assertEquals(C.TIME_UNSET, raw.single().durationUs)

        val timing = SubtitleTiming()
        timing.offsetMs = 1_500L
        val shifted = parseAll(
            OffsetSubtitleParserFactory(DefaultSubtitleParserFactory(), timing).create(format),
            sample
        )
        assertEquals(1, shifted.size)
        assertEquals(1_500_000L, shifted.single().startTimeUs)
        assertEquals(C.TIME_UNSET, shifted.single().durationUs)
    }

    @Test
    fun cea708SampleBytesDecodeAndShiftWithOffset() {
        val format = Format.Builder()
            .setSampleMimeType(MimeTypes.APPLICATION_CEA708)
            .setAccessibilityChannel(1)
            .build()
        val sample = cea708Sample("test subtitle")

        val raw = parseAll(CeaCaptionParser(format), sample)
        assertEquals(1, raw.size)
        assertEquals(0L, raw.single().startTimeUs)
        assertEquals(C.TIME_UNSET, raw.single().durationUs)

        val timing = SubtitleTiming()
        timing.offsetMs = -750L
        val shifted = parseAll(
            OffsetSubtitleParserFactory(DefaultSubtitleParserFactory(), timing).create(format),
            sample
        )
        assertEquals(1, shifted.size)
        assertEquals(-750_000L, shifted.single().startTimeUs)
        assertEquals(C.TIME_UNSET, shifted.single().durationUs)
    }

    @Test
    fun parserFactoryAddsCeaSupportAndKeepsDelegateBehavior() {
        val factory = OffsetSubtitleParserFactory(DefaultSubtitleParserFactory(), SubtitleTiming())
        val cea = Format.Builder().setSampleMimeType(MimeTypes.APPLICATION_CEA708).build()
        val vtt = Format.Builder().setSampleMimeType(MimeTypes.TEXT_VTT).build()
        assertTrue(factory.supportsFormat(cea))
        assertEquals(Format.CUE_REPLACEMENT_BEHAVIOR_REPLACE, factory.getCueReplacementBehavior(cea))
        assertTrue(factory.supportsFormat(vtt))
        assertEquals(
            DefaultSubtitleParserFactory().getCueReplacementBehavior(vtt),
            factory.getCueReplacementBehavior(vtt)
        )
    }

    @Test
    fun utf8AndWindows1252SubtitleEncodingsAreDetected() {
        val french = "1\n00:00:01,000 --> 00:00:02,000\nCafé déjà vu, señor\n"
        val utf8 = french.toByteArray(StandardCharsets.UTF_8)
        assertEquals(StandardCharsets.UTF_8, detectSubtitleEncoding(utf8))
        assertEquals(null, transcodeSubtitleToUtf8(utf8))

        val western = Charset.forName("windows-1252")
        val cp1252 = french.toByteArray(western)
        assertEquals(western, detectSubtitleEncoding(cp1252))
        val converted = transcodeSubtitleToUtf8(cp1252)
        assertTrue(converted != null)
        assertEquals(french, String(converted!!, StandardCharsets.UTF_8))
    }

    @Test
    fun utf16BomAndBomlessUtf16AreConvertedToUtf8() {
        val text = "1\n00:00:01,000 --> 00:00:02,000\nCafé déjà vu\n"
        val le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
            text.toByteArray(StandardCharsets.UTF_16LE)
        assertEquals(StandardCharsets.UTF_16LE, detectSubtitleEncoding(le))
        assertEquals(text, String(transcodeSubtitleToUtf8(le)!!, StandardCharsets.UTF_8))

        val be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) +
            text.toByteArray(StandardCharsets.UTF_16BE)
        assertEquals(StandardCharsets.UTF_16BE, detectSubtitleEncoding(be))
        assertEquals(text, String(transcodeSubtitleToUtf8(be)!!, StandardCharsets.UTF_8))

        val bomless = text.toByteArray(StandardCharsets.UTF_16LE)
        assertEquals(StandardCharsets.UTF_16LE, detectSubtitleEncoding(bomless))
        assertEquals(text, String(transcodeSubtitleToUtf8(bomless)!!, StandardCharsets.UTF_8))

        val cyrillic = "1\n00:00:01,000 --> 00:00:02,000\nПривет мир\n"
        val bomlessCyrillic = cyrillic.toByteArray(StandardCharsets.UTF_16LE)
        assertEquals(StandardCharsets.UTF_16LE, detectSubtitleEncoding(bomlessCyrillic))
        assertEquals(
            cyrillic,
            String(transcodeSubtitleToUtf8(bomlessCyrillic)!!, StandardCharsets.UTF_8)
        )
    }

    @Test
    fun legacyCyrillicAndJapaneseSubtitlesAreDetected() {
        val russian = "1\n00:00:01,000 --> 00:00:02,000\nПривет мир, как дела?\n"
        val cp1251 = russian.toByteArray(Charset.forName("windows-1251"))
        assertEquals(Charset.forName("windows-1251"), detectSubtitleEncoding(cp1251))
        assertEquals(russian, String(transcodeSubtitleToUtf8(cp1251)!!, StandardCharsets.UTF_8))

        val japanese = "1\n00:00:01,000 --> 00:00:02,000\nこんにちは世界\n"
        val shiftJis = japanese.toByteArray(Charset.forName("Shift_JIS"))
        assertEquals(Charset.forName("Shift_JIS"), detectSubtitleEncoding(shiftJis))
        assertEquals(japanese, String(transcodeSubtitleToUtf8(shiftJis)!!, StandardCharsets.UTF_8))
    }

    @Test
    fun sideLoadedParserTranscodesLegacyEncodingAndLeavesEmbeddedBytesAlone() {
        val text = "Café déjà vu"
        val bytes = text.toByteArray(Charset.forName("windows-1252"))
        val sideLoaded = Format.Builder()
            .setSampleMimeType(MimeTypes.APPLICATION_SUBRIP)
            .setId("external:content://subs/1")
            .build()
        val addon = sideLoaded.buildUpon().setId("addon:https://subs.example/1.srt").build()
        val embedded = sideLoaded.buildUpon().setId("container:1").build()
        assertTrue(isSideLoadedSubtitleFormat(sideLoaded))
        assertTrue(isSideLoadedSubtitleFormat(addon))
        assertTrue(!isSideLoadedSubtitleFormat(embedded))

        val captured = mutableListOf<String>()
        val timing = SubtitleTiming()
        timing.offsetMs = 500L
        val factory = OffsetSubtitleParserFactory(CapturingParserFactory(captured), timing)

        val sideEmitted = parseAll(factory.create(sideLoaded), bytes)
        assertEquals(text, captured.single())
        assertEquals(1_500_000L, sideEmitted.single().startTimeUs)

        captured.clear()
        parseAll(factory.create(embedded), bytes)
        assertEquals(
            String(bytes, StandardCharsets.UTF_8),
            captured.single()
        )
    }

    private fun parseAll(parser: SubtitleParser, sample: ByteArray): List<CuesWithTiming> {
        val emitted = mutableListOf<CuesWithTiming>()
        parser.parse(
            sample,
            0,
            sample.size,
            SubtitleParser.OutputOptions.allCues(),
            Consumer { emitted += it }
        )
        return emitted
    }

    /** CEA-608 field 1 packets, each byte carrying odd parity as in a real stream. */
    private fun cea608Packets(vararg bytePairs: Pair<Int, Int>): ByteArray {
        val header = 0xFC
        val sample = ByteArray(bytePairs.size * 3)
        bytePairs.forEachIndexed { index, (cc1, cc2) ->
            sample[index * 3] = header.toByte()
            sample[index * 3 + 1] = oddParity(cc1)
            sample[index * 3 + 2] = oddParity(cc2)
        }
        return sample
    }

    private fun oddParity(value: Int): Byte {
        val byte = if (Integer.bitCount(value) % 2 == 0) value or 0x80 else value
        return byte.toByte()
    }

    /** CEA-708 DTVCC byte pairs with a window definition and one text line. */
    private fun cea708Sample(text: String): ByteArray {
        val windowDefinition = byteArrayOf(
            0x98.toByte(), // DF0: define window 0
            0x20, // visible, row and column lock off, priority 0
            (0xF0 or 50).toByte(), // relative positioning, anchor vertical
            50, // anchor horizontal
            10, // anchor point 0, row count 10
            30, // column count 30
            0x09 // window style 1, pen style 1
        )
        val setCurrentWindow = byteArrayOf(0x80.toByte()) // CW0
        val blockData = windowDefinition + setCurrentWindow + text.toByteArray(Charsets.UTF_8)
        val serviceBlock = byteArrayOf(((1 shl 5) or blockData.size).toByte()) + blockData

        val packetHeader = ((serviceBlock.size + 2) / 2).toByte()
        val packet = if (serviceBlock.size % 2 == 0) {
            byteArrayOf(packetHeader) + serviceBlock + byteArrayOf(0)
        } else {
            byteArrayOf(packetHeader) + serviceBlock
        }
        val pairs = ArrayList<Byte>()
        for ((index, value) in packet.withIndex()) {
            if (index == 0) pairs += 0x07.toByte() // DTVCC_PACKET_START
            else if (index % 2 == 0) pairs += 0x06.toByte() // DTVCC_PACKET_DATA
            pairs += value
        }
        pairs += 0x02.toByte() // DTVCC_PACKET_END
        pairs += 0x00.toByte()
        pairs += 0x00.toByte()
        return pairs.toByteArray()
    }

    private companion object {
        init {
            // Media3's ParsableByteArray.isRunningInTest() passes Build.FINGERPRINT to
            // Ascii.equalsIgnoreCase, which throws when it is null. The mockable android.jar
            // used by local unit tests leaves it null, so mark the JVM as a Robolectric-like
            // test build before any decoder reads a byte. Local JVM only; on a device the
            // field is already set.
            if (Build.FINGERPRINT == null) {
                val unsafeClass = Class.forName("sun.misc.Unsafe")
                val unsafeField = unsafeClass.getDeclaredField("theUnsafe")
                unsafeField.isAccessible = true
                val unsafe = unsafeField.get(null)
                val fingerprint = Build::class.java.getDeclaredField("FINGERPRINT")
                val base = unsafeClass
                    .getMethod("staticFieldBase", java.lang.reflect.Field::class.java)
                    .invoke(unsafe, fingerprint)
                val offset = unsafeClass
                    .getMethod("staticFieldOffset", java.lang.reflect.Field::class.java)
                    .invoke(unsafe, fingerprint) as Long
                unsafeClass
                    .getMethod(
                        "putObject",
                        Any::class.java,
                        Long::class.javaPrimitiveType,
                        Any::class.java
                    )
                    .invoke(unsafe, base, offset, "robolectric")
            }
        }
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

    private class CapturingParserFactory(
        private val captured: MutableList<String>
    ) : SubtitleParser.Factory {
        override fun supportsFormat(format: Format): Boolean = true

        override fun getCueReplacementBehavior(format: Format): Int =
            Format.CUE_REPLACEMENT_BEHAVIOR_REPLACE

        override fun create(format: Format): SubtitleParser = object : SubtitleParser {
            override fun getCueReplacementBehavior(): Int =
                Format.CUE_REPLACEMENT_BEHAVIOR_REPLACE

            override fun parse(
                data: ByteArray,
                offset: Int,
                length: Int,
                outputOptions: SubtitleParser.OutputOptions,
                output: Consumer<CuesWithTiming>
            ) {
                captured += String(data, offset, length, StandardCharsets.UTF_8)
                output.accept(CuesWithTiming(emptyList<Cue>(), 1_000_000L, 500_000L))
            }
        }
    }
}
