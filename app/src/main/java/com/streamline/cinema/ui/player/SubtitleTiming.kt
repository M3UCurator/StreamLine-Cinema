@file:OptIn(UnstableApi::class)

package com.streamline.cinema.ui.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.Consumer
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.SubtitleParser
import java.util.Locale

/** Step used by the subtitle sync stepper in the subtitles panel. */
internal const val SUBTITLE_SYNC_STEP_MS = 500L

/** Largest subtitle offset accepted in either direction. */
internal const val SUBTITLE_SYNC_LIMIT_MS = 60_000L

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

/** Wraps Media3's default parser so every extracted cue carries the sync offset. */
internal class OffsetSubtitleParserFactory(
    private val delegate: SubtitleParser.Factory,
    private val timing: SubtitleTiming
) : SubtitleParser.Factory {

    override fun supportsFormat(format: Format): Boolean = delegate.supportsFormat(format)

    override fun getCueReplacementBehavior(format: Format): Int =
        delegate.getCueReplacementBehavior(format)

    override fun create(format: Format): SubtitleParser =
        OffsetSubtitleParser(delegate.create(format), timing)
}

internal class OffsetSubtitleParser(
    private val delegate: SubtitleParser,
    private val timing: SubtitleTiming
) : SubtitleParser {

    override fun getCueReplacementBehavior(): Int = delegate.getCueReplacementBehavior()

    override fun reset() = delegate.reset()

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
