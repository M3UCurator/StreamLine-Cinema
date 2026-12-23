@file:OptIn(UnstableApi::class)

package com.streamline.cinema.ui.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Consumer
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.SubtitleDecoder
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.text.cea.Cea608Decoder
import androidx.media3.extractor.text.cea.Cea708Decoder
import java.util.Locale

/** Step used by the subtitle sync stepper in the subtitles panel. */
internal const val SUBTITLE_SYNC_STEP_MS = 500L

/** Largest subtitle offset accepted in either direction. */
internal const val SUBTITLE_SYNC_LIMIT_MS = 60_000L

private val CEA_CAPTION_MIMES = setOf(
    MimeTypes.APPLICATION_CEA608,
    MimeTypes.APPLICATION_MP4CEA608,
    MimeTypes.APPLICATION_CEA708
)

private val CC_LABEL = Regex("\\bcc\\d*\\b|\\bclosed[ -]?captions?\\b", RegexOption.IGNORE_CASE)

/**
 * Shared, live subtitle offset holder. Media3 reads it when subtitle cues are
 * parsed; MPV and VLC read it through their own delay properties. A positive
 * value shows subtitles later.
 */
internal class SubtitleTiming {
    @Volatile var offsetMs: Long = 0L
}

internal fun clampSubtitleSync(offsetMs: Long): Long =
    offsetMs.coerceIn(-SUBTITLE_SYNC_LIMIT_MS, SUBTITLE_SYNC_LIMIT_MS)

internal fun formatSubtitleSync(offsetMs: Long): String =
    if (offsetMs == 0L) {
        "0.0 s"
    } else {
        String.format(Locale.US, "%+.1f s", offsetMs / 1000.0)
    }

/** Result of applying one subtitle sync step or reset. */
internal data class SubtitleSyncResult(
    val offsetMs: Long,
    val reload: Boolean,
    val seekMs: Long?
)

/** Plans a subtitle sync change without keeping a local function in PlayerScreen. */
internal fun planSubtitleSync(
    currentMs: Long,
    requestedMs: Long,
    hasPlayer: Boolean,
    isNative: Boolean,
    isLive: Boolean,
    positionMs: Long
): SubtitleSyncResult {
    val next = clampSubtitleSync(requestedMs)
    if (next == currentMs) return SubtitleSyncResult(currentMs, false, null)
    return SubtitleSyncResult(
        offsetMs = next,
        reload = hasPlayer && !isNative,
        seekMs = if (isLive || !hasPlayer) null else positionMs.takeIf { it > 1_000 }
    )
}

/** A positive offset moves cues later; a negative offset moves them earlier. */
internal fun shiftCuesWithTiming(cues: CuesWithTiming, offsetMs: Long): CuesWithTiming {
    if (offsetMs == 0L || cues.startTimeUs == C.TIME_UNSET) return cues
    return CuesWithTiming(
        cues.cues,
        cues.startTimeUs + offsetMs * 1000L,
        cues.durationUs
    )
}

internal fun isCeaCaptionMime(mimeType: String?): Boolean =
    mimeType != null && mimeType in CEA_CAPTION_MIMES

/**
 * Stable key for a saved subtitle sync offset. Live channels are not saved
 * (null); catalog titles use the item key plus episode, and direct files use
 * the URL without its query or fragment.
 */
internal fun subtitleOffsetKey(
    itemKey: String?,
    season: Int,
    episode: Int,
    playbackUrl: String?,
    isLive: Boolean
): String? {
    if (isLive) return null
    val title = itemKey?.trim()?.takeIf { it.isNotEmpty() }
    if (title != null) {
        return if (season > 0 || episode > 0) {
            "item:$title:s${season}e$episode"
        } else {
            "item:$title"
        }
    }
    val url = playbackUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return "url:" + url.substringBefore('#').substringBefore('?')
}

/** Short accessibility tags shown next to a subtitle track in the panel. */
internal fun subtitleAccessibilityTags(format: Format): List<String> {
    val tags = ArrayList<String>(2)
    if (isClosedCaptionFormat(format)) tags += "CC"
    if (isSdhFormat(format)) tags += "SDH"
    return tags
}

private fun isClosedCaptionFormat(format: Format): Boolean =
    isCeaCaptionMime(format.sampleMimeType) ||
        isCeaCaptionMime(format.codecs) ||
        (format.roleFlags and (C.ROLE_FLAG_CAPTION or C.ROLE_FLAG_TRANSCRIBES_DIALOG)) != 0 ||
        format.label?.let { CC_LABEL.containsMatchIn(it) } == true

private fun isSdhFormat(format: Format): Boolean {
    if ((format.roleFlags and C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND) != 0) return true
    val label = format.label?.lowercase(Locale.ROOT) ?: return false
    return label.contains("sdh") ||
        label.contains("hearing") ||
        label.contains("deaf")
}

internal fun textTrackLabel(format: Format, index: Int): String {
    val language = format.language?.let { tag ->
        runCatching { Locale.forLanguageTag(tag).displayLanguage }.getOrNull()
    }
    val label = format.label?.takeIf { it.isNotBlank() }
    val labelLower = label?.lowercase(Locale.ROOT).orEmpty()
    val tags = subtitleAccessibilityTags(format).filterNot { tag ->
        when (tag) {
            "CC" -> CC_LABEL.containsMatchIn(labelLower)
            "SDH" -> labelLower.contains("sdh") ||
                labelLower.contains("hearing") ||
                labelLower.contains("deaf")
            else -> false
        }
    }
    val webVtt = listOf(format.sampleMimeType, format.codecs).any {
        it == MimeTypes.TEXT_VTT || it == MimeTypes.APPLICATION_MP4VTT
    }
    val parts = buildList {
        language?.takeIf { it.isNotBlank() }?.let { add(it) }
        label?.let { add(it) }
        addAll(tags)
        if (webVtt) add("WebVTT")
    }
    return parts.ifEmpty { listOf("Subtitles ${index + 1}") }.joinToString(" · ")
}

/**
 * Wraps Media3's default parser so every extracted cue carries the sync offset.
 *
 * Embedded CEA-608/708 captions bypass the default parser factory and are
 * decoded in the renderer. This factory adds a parser for them so their
 * samples are transcoded during extraction and the same offset wrapper applies.
 */
internal class OffsetSubtitleParserFactory(
    private val delegate: SubtitleParser.Factory,
    private val timing: SubtitleTiming
) : SubtitleParser.Factory {

    override fun supportsFormat(format: Format): Boolean =
        isCeaCaptionMime(format.sampleMimeType) || delegate.supportsFormat(format)

    override fun getCueReplacementBehavior(format: Format): Int =
        if (isCeaCaptionMime(format.sampleMimeType)) {
            Format.CUE_REPLACEMENT_BEHAVIOR_REPLACE
        } else {
            delegate.getCueReplacementBehavior(format)
        }

    override fun create(format: Format): SubtitleParser {
        val parser = if (isCeaCaptionMime(format.sampleMimeType)) {
            CeaCaptionParser(format)
        } else {
            delegate.create(format)
        }
        // Side-loaded text subtitle files often use a legacy encoding; convert
        // them to UTF-8 before the parser reads them. CEA captions are binary
        // and must keep their original bytes.
        val prepared = if (!isCeaCaptionMime(format.sampleMimeType) &&
            isSideLoadedSubtitleFormat(format)
        ) {
            EncodingSubtitleParser(parser)
        } else {
            parser
        }
        return OffsetSubtitleParser(prepared, timing)
    }
}

/**
 * Drives Media3's stateful CEA-608/708 decoders as a [SubtitleParser]. Each
 * sample is decoded synchronously and emits the current caption state with a
 * zero relative start time. Media3's transcoding layer adds the sample time,
 * so the sync wrapper can shift the result by the session offset.
 */
internal class CeaCaptionParser(format: Format) : SubtitleParser {

    private val decoder: SubtitleDecoder = when (format.sampleMimeType) {
        MimeTypes.APPLICATION_CEA708 ->
            Cea708Decoder(format.accessibilityChannel, format.initializationData)
        else -> Cea608Decoder(
            format.sampleMimeType ?: MimeTypes.APPLICATION_CEA608,
            format.accessibilityChannel,
            Cea608Decoder.MIN_DATA_CHANNEL_TIMEOUT_MS
        )
    }

    override fun getCueReplacementBehavior(): Int =
        Format.CUE_REPLACEMENT_BEHAVIOR_REPLACE

    override fun parse(
        data: ByteArray,
        offset: Int,
        length: Int,
        outputOptions: SubtitleParser.OutputOptions,
        output: Consumer<CuesWithTiming>
    ) {
        val input = decoder.dequeueInputBuffer() ?: return
        input.clear()
        // The real sample time arrives from Media3's transcoding layer. The
        // decoder state machine only needs a stable clock, so drive it at zero.
        input.timeUs = 0L
        input.ensureSpaceForWrite(length)
        input.data!!.put(data, offset, length)
        input.flip()
        decoder.queueInputBuffer(input)
        decoder.setPositionUs(0L)
        while (true) {
            val decoded = decoder.dequeueOutputBuffer() ?: break
            if (decoded.isEndOfStream()) {
                decoded.release()
                continue
            }
            val cues = decoded.getCues(0L)
            decoded.release()
            output.accept(CuesWithTiming(cues, 0L, C.TIME_UNSET))
        }
    }

    override fun reset() {
        decoder.flush()
    }
}

internal class OffsetSubtitleParser(
    private val delegate: SubtitleParser,
    private val timing: SubtitleTiming
) : SubtitleParser by delegate {

    override fun parse(
        data: ByteArray,
        offset: Int,
        length: Int,
        outputOptions: SubtitleParser.OutputOptions,
        output: Consumer<CuesWithTiming>
    ) {
        delegate.parse(data, offset, length, outputOptions) { cues ->
            output.accept(shiftCuesWithTiming(cues, timing.offsetMs))
        }
    }
}
