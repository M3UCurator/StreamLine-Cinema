@file:OptIn(UnstableApi::class)

package com.streamline.cinema.ui.player

import androidx.media3.common.Format
import androidx.media3.common.util.Consumer
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.SubtitleParser
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * True when [format] was built from a side-loaded subtitle configuration
 * (a picked local file or a subtitle addon track).
 */
internal fun isSideLoadedSubtitleFormat(format: Format): Boolean {
    val id = format.id ?: return false
    return id.startsWith("external:") || id.startsWith("addon:")
}

/**
 * Transcodes side-loaded subtitle bytes to UTF-8 before Media3's text parsers
 * read them. Media3 only honours UTF-8/UTF-16 byte-order marks; legacy
 * single-byte and CJK encodings would otherwise turn into replacement
 * characters.
 */
internal class EncodingSubtitleParser(
    private val delegate: SubtitleParser
) : SubtitleParser by delegate {

    override fun parse(
        data: ByteArray,
        offset: Int,
        length: Int,
        outputOptions: SubtitleParser.OutputOptions,
        output: Consumer<CuesWithTiming>
    ) {
        val converted = transcodeSubtitleToUtf8(data, offset, length)
        if (converted == null) {
            delegate.parse(data, offset, length, outputOptions, output)
        } else {
            delegate.parse(converted, 0, converted.size, outputOptions, output)
        }
    }
}

private data class Bom(val charset: Charset, val length: Int)

private data class LegacyCandidate(
    val charset: Charset,
    val script: Int,
    val strict: Boolean = false,
    val anyScript: Boolean = false,
    val cjkKind: Int = CJK_NONE,
    val common: Set<Char> = emptySet(),
    val rare: Set<Char> = emptySet()
)

private const val SCRIPT_LATIN = 0
private const val SCRIPT_GREEK = 1
private const val SCRIPT_CYRILLIC = 2
private const val SCRIPT_HEBREW = 3
private const val SCRIPT_ARABIC = 4
private const val SCRIPT_THAI = 5
private const val SCRIPT_CJK = 6
private const val SCRIPT_OTHER = 7

private const val CJK_NONE = 0
private const val CJK_JAPANESE = 1
private const val CJK_CHINESE = 2
private const val CJK_KOREAN = 3

private val CYRILLIC_FREQUENT = "оеаинтсрвл".toSet()
private val GREEK_FREQUENT = "αεηιουωτσςνρ".toSet()
private val HEBREW_FREQUENT = "יוהאלנרמתבשלעכ".toSet()
private val ARABIC_FREQUENT = "اليمونرهتعبسكد".toSet()
private val THAI_FREQUENT = "านรอเ้งมยวลกดทตบปคจขชพ".toSet()

private val LEGACY_CANDIDATES: List<LegacyCandidate> = buildList {
    charsetOrNull("windows-1252")?.let {
        add(
            LegacyCandidate(
                charset = it,
                script = SCRIPT_LATIN,
                common = "áéíóúäöüßàèçñâêôûãõåæø".toSet(),
                rare = "ðþ÷îòìïëúûýÿ".toSet()
            )
        )
    }
    charsetOrNull("windows-1251")?.let {
        add(LegacyCandidate(it, SCRIPT_CYRILLIC))
    }
    charsetOrNull("KOI8-R")?.let {
        add(LegacyCandidate(it, SCRIPT_CYRILLIC))
    }
    charsetOrNull("windows-1250")?.let {
        add(
            LegacyCandidate(
                charset = it,
                script = SCRIPT_LATIN,
                common = "áčďéěíňóřšťúůýžäöüß".toSet(),
                rare = "ðþ".toSet()
            )
        )
    }
    charsetOrNull("windows-1254")?.let {
        add(
            LegacyCandidate(
                charset = it,
                script = SCRIPT_LATIN,
                common = "çğıöşüâîû".toSet(),
                rare = "ðþ".toSet()
            )
        )
    }
    charsetOrNull("windows-1257")?.let {
        add(
            LegacyCandidate(
                charset = it,
                script = SCRIPT_LATIN,
                common = "ąčęėįšųūž".toSet()
            )
        )
    }
    charsetOrNull("windows-1253")?.let {
        add(LegacyCandidate(it, SCRIPT_GREEK))
    }
    charsetOrNull("windows-1255")?.let {
        add(LegacyCandidate(it, SCRIPT_HEBREW))
    }
    charsetOrNull("windows-1256")?.let {
        add(LegacyCandidate(it, SCRIPT_ARABIC))
    }
    charsetOrNull("windows-874")?.let {
        add(LegacyCandidate(it, SCRIPT_THAI))
    }
    charsetOrNull("Shift_JIS")?.let {
        add(LegacyCandidate(it, SCRIPT_CJK, strict = true, cjkKind = CJK_JAPANESE))
    }
    charsetOrNull("EUC-JP")?.let {
        add(LegacyCandidate(it, SCRIPT_CJK, strict = true, cjkKind = CJK_JAPANESE))
    }
    charsetOrNull("GBK")?.let {
        add(LegacyCandidate(it, SCRIPT_CJK, strict = true, cjkKind = CJK_CHINESE))
    }
    charsetOrNull("Big5")?.let {
        add(LegacyCandidate(it, SCRIPT_CJK, strict = true, cjkKind = CJK_CHINESE))
    }
    charsetOrNull("EUC-KR")?.let {
        add(LegacyCandidate(it, SCRIPT_CJK, strict = true, cjkKind = CJK_KOREAN))
    }
    // BOM-less UTF-16 whose text has too few NUL bytes for the quick pair
    // heuristic still wins once scored as real text against legacy decodes.
    charsetOrNull("UTF-16LE")?.let {
        add(LegacyCandidate(it, SCRIPT_OTHER, strict = true, anyScript = true))
    }
    charsetOrNull("UTF-16BE")?.let {
        add(LegacyCandidate(it, SCRIPT_OTHER, strict = true, anyScript = true))
    }
}

internal fun detectSubtitleEncoding(
    data: ByteArray,
    offset: Int = 0,
    length: Int = data.size - offset
): Charset {
    if (length <= 0) return StandardCharsets.UTF_8
    bomAt(data, offset, length)?.let { return it.charset }
    return detectWithoutBom(data, offset, length)
}

/**
 * Returns UTF-8 bytes for a side-loaded subtitle sample, or null when the
 * sample is already UTF-8 (or UTF-8 with BOM) and needs no conversion.
 */
internal fun transcodeSubtitleToUtf8(
    data: ByteArray,
    offset: Int = 0,
    length: Int = data.size - offset
): ByteArray? {
    if (length <= 0) return null
    val bom = bomAt(data, offset, length)
    val charset = bom?.charset ?: detectWithoutBom(data, offset, length)
    if (charset == StandardCharsets.UTF_8) return null
    val skip = bom?.length ?: 0
    val text = String(data, offset + skip, length - skip, charset)
    return text.toByteArray(StandardCharsets.UTF_8)
}

private fun bomAt(data: ByteArray, offset: Int, length: Int): Bom? {
    fun byteAt(index: Int): Int = data[offset + index].toInt() and 0xFF
    if (length >= 4) {
        if (byteAt(0) == 0xFF && byteAt(1) == 0xFE && byteAt(2) == 0 && byteAt(3) == 0) {
            charsetOrNull("UTF-32LE")?.let { return Bom(it, 4) }
        }
        if (byteAt(0) == 0 && byteAt(1) == 0 && byteAt(2) == 0xFE && byteAt(3) == 0xFF) {
            charsetOrNull("UTF-32BE")?.let { return Bom(it, 4) }
        }
    }
    if (length >= 3 && byteAt(0) == 0xEF && byteAt(1) == 0xBB && byteAt(2) == 0xBF) {
        return Bom(StandardCharsets.UTF_8, 3)
    }
    if (length >= 2 && byteAt(0) == 0xFF && byteAt(1) == 0xFE) {
        return Bom(StandardCharsets.UTF_16LE, 2)
    }
    if (length >= 2 && byteAt(0) == 0xFE && byteAt(1) == 0xFF) {
        return Bom(StandardCharsets.UTF_16BE, 2)
    }
    return null
}

private fun detectWithoutBom(data: ByteArray, offset: Int, length: Int): Charset {
    detectUtf16WithoutBom(data, offset, length)?.let { return it }
    if (isValidUtf8Text(data, offset, length)) return StandardCharsets.UTF_8
    return detectLegacyEncoding(data, offset, length)
}

private fun isValidUtf8Text(data: ByteArray, offset: Int, length: Int): Boolean {
    if (length <= 0) return true
    // BOM-less UTF-16 can be valid UTF-8 byte-wise (for example Cyrillic
    // U+04xx puts 0x04 between pairs); real UTF-8 text has no C0 controls.
    val end = offset + length
    for (index in offset until end) {
        val value = data[index].toInt() and 0xFF
        if (value < 0x20 && value != 0x09 && value != 0x0A &&
            value != 0x0C && value != 0x0D
        ) {
            return false
        }
    }
    val decoder = StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    return try {
        decoder.decode(ByteBuffer.wrap(data, offset, length))
        true
    } catch (_: CharacterCodingException) {
        false
    }
}

private fun detectUtf16WithoutBom(
    data: ByteArray,
    offset: Int,
    length: Int
): Charset? {
    val sample = minOf(length, 4096) and 1.inv()
    if (sample < 8) return null
    val pairs = sample / 2
    var evenZeros = 0
    var oddZeros = 0
    for (index in 0 until pairs) {
        if (data[offset + index * 2].toInt() == 0) evenZeros++
        if (data[offset + index * 2 + 1].toInt() == 0) oddZeros++
    }
    val minZeros = (pairs / 3).coerceAtLeast(1)
    return when {
        oddZeros >= minZeros && evenZeros * 4 < oddZeros -> StandardCharsets.UTF_16LE
        evenZeros >= minZeros && oddZeros * 4 < evenZeros -> StandardCharsets.UTF_16BE
        else -> null
    }
}

private fun detectLegacyEncoding(
    data: ByteArray,
    offset: Int,
    length: Int
): Charset {
    var best: Charset? = null
    var bestScore = Double.NEGATIVE_INFINITY
    for (candidate in LEGACY_CANDIDATES) {
        val text = decodeOrNull(candidate.charset, data, offset, length, candidate.strict) ?: continue
        val score = scoreDecoded(text, candidate)
        if (score > bestScore) {
            bestScore = score
            best = candidate.charset
        }
    }
    return best ?: charsetOrNull("windows-1252") ?: StandardCharsets.ISO_8859_1
}

private fun decodeOrNull(
    charset: Charset,
    data: ByteArray,
    offset: Int,
    length: Int,
    strict: Boolean
): String? {
    val action = if (strict) CodingErrorAction.REPORT else CodingErrorAction.REPLACE
    val decoder = charset.newDecoder()
        .onMalformedInput(action)
        .onUnmappableCharacter(action)
    return try {
        decoder.decode(ByteBuffer.wrap(data, offset, length)).toString()
    } catch (_: CharacterCodingException) {
        null
    }
}

private fun scoreDecoded(text: String, candidate: LegacyCandidate): Double {
    var score = 0.0
    var scriptMask = 0
    var index = 0
    val limit = minOf(text.length, 64_000)

    fun flushWord() {
        if (scriptMask != 0) {
            if (Integer.bitCount(scriptMask) > 1) score -= 4.0
            scriptMask = 0
        }
    }

    while (index < limit) {
        val cp = text.codePointAt(index)
        index += Character.charCount(cp)
        if (Character.isLetter(cp)) {
            val script = scriptGroupOf(cp)
            if (script >= 0) scriptMask = scriptMask or (1 shl script)
            score += letterScore(cp, script, candidate)
        } else {
            flushWord()
            when {
                cp == ' '.code || cp == '\n'.code || cp == '\r'.code || cp == '\t'.code -> Unit
                cp < 0x20 || cp in 0x7F..0x9F || cp == 0xFFFD ||
                    cp in 0xE000..0xF8FF -> score -= 25.0
                cp > 0x7F && !isAllowedPunctuation(cp) -> score -= 0.4
            }
        }
    }
    flushWord()
    return score
}

private fun letterScore(cp: Int, script: Int, candidate: LegacyCandidate): Double {
    if (candidate.anyScript) {
        return if (cp < 0x80) 1.0 else if (script == SCRIPT_OTHER) 0.5 else 1.0
    }
    if (cp < 0x80) return if (candidate.script == SCRIPT_LATIN) 1.0 else 0.05
    if (script != candidate.script) return -2.0
    return when (candidate.script) {
        SCRIPT_LATIN -> {
            val c = cp.toChar().lowercaseChar()
            when {
                c in candidate.rare -> -0.8
                c in candidate.common -> 1.0
                else -> 0.45
            }
        }
        SCRIPT_CYRILLIC -> scriptFrequencyScore(cp, CYRILLIC_FREQUENT)
        SCRIPT_GREEK -> scriptFrequencyScore(cp, GREEK_FREQUENT)
        SCRIPT_HEBREW -> scriptFrequencyScore(cp, HEBREW_FREQUENT)
        SCRIPT_ARABIC -> scriptFrequencyScore(cp, ARABIC_FREQUENT)
        SCRIPT_THAI -> scriptFrequencyScore(cp, THAI_FREQUENT)
        SCRIPT_CJK -> cjkLetterScore(cp, candidate)
        else -> 0.5
    }
}

private fun scriptFrequencyScore(cp: Int, frequent: Set<Char>): Double {
    val c = cp.toChar().lowercaseChar()
    return if (c in frequent) 1.0 else 0.5
}

private fun cjkLetterScore(cp: Int, candidate: LegacyCandidate): Double {
    if (cp in 0xFF61..0xFF9F) return -1.0
    val kana = cp in 0x3040..0x30FF
    val han = cp in 0x3400..0x4DBF || cp in 0x4E00..0x9FFF
    val hangul = cp in 0xAC00..0xD7AF || cp in 0x1100..0x11FF || cp in 0x3130..0x318F
    return when (candidate.cjkKind) {
        CJK_JAPANESE -> when {
            kana -> 1.2
            han -> 0.8
            hangul -> -1.0
            else -> 0.2
        }
        CJK_CHINESE -> when {
            han -> 1.0
            kana || hangul -> -1.0
            else -> 0.2
        }
        CJK_KOREAN -> when {
            hangul -> 1.2
            han -> 0.5
            kana -> -1.0
            else -> 0.2
        }
        else -> 0.5
    }
}

private fun scriptGroupOf(cp: Int): Int = when {
    cp < 0x80 -> SCRIPT_LATIN
    cp in 0x00C0..0x024F || cp in 0x1E00..0x1EFF -> SCRIPT_LATIN
    cp in 0x0370..0x03FF || cp in 0x1F00..0x1FFF -> SCRIPT_GREEK
    cp in 0x0400..0x052F -> SCRIPT_CYRILLIC
    cp in 0x0590..0x05FF -> SCRIPT_HEBREW
    cp in 0x0600..0x06FF || cp in 0x0750..0x077F || cp in 0x08A0..0x08FF ||
        cp in 0xFB50..0xFDFF || cp in 0xFE70..0xFEFF -> SCRIPT_ARABIC
    cp in 0x0E00..0x0E7F -> SCRIPT_THAI
    cp in 0x2E80..0x9FFF || cp in 0xAC00..0xD7AF || cp in 0x1100..0x11FF ||
        cp in 0x3130..0x318F || cp in 0xF900..0xFAFF -> SCRIPT_CJK
    else -> SCRIPT_OTHER
}

private fun isAllowedPunctuation(cp: Int): Boolean =
    cp in 0x00A0..0x00BF ||
        cp in 0x2000..0x206F ||
        cp in 0x3000..0x303F ||
        cp in 0xFF01..0xFF60

private fun charsetOrNull(name: String): Charset? =
    runCatching { Charset.forName(name) }.getOrNull()
