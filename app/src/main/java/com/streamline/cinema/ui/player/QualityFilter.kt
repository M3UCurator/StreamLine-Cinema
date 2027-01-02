package com.streamline.cinema.ui.player

import androidx.media3.common.C
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import com.streamline.cinema.data.PlaybackOption
import com.streamline.cinema.data.QualityLimit
import com.streamline.cinema.data.SourceSizeLimit
import com.streamline.cinema.data.StreamQualityPreset
import java.util.Locale

/** Distinct supported video heights in a stream, lowest first. */
internal fun videoTrackHeights(tracks: Tracks?): List<Int> {
    val heights = sortedSetOf<Int>()
    tracks?.groups.orEmpty()
        .filter { it.type == C.TRACK_TYPE_VIDEO }
        .forEach { group ->
            for (index in 0 until group.length) {
                if (!group.isTrackSupported(index)) continue
                val height = group.getTrackFormat(index).height
                if (height > 0) heights += height
            }
        }
    return heights.toList()
}

/** One supported video rendition, with the group and index needed to pin it. */
internal data class VideoTrackOption(
    val id: String,
    val label: String,
    val height: Int,
    val bitrate: Int,
    val fps: Float,
    val group: TrackGroup,
    val trackIndex: Int,
    val selected: Boolean
)

/** Bitrate text for a track row; 0 means the stream gave none. */
internal fun formatTrackBitrate(bitrate: Int): String = when {
    bitrate <= 0 -> "Unknown bitrate"
    bitrate >= 1_000_000 -> String.format(Locale.US, "%.2f Mbps", bitrate / 1_000_000.0)
    else -> String.format(Locale.US, "%.0f kbps", bitrate / 1_000.0)
}

/** Resolution, bitrate and frame-rate text for one video track row. */
internal fun videoTrackLabel(width: Int, height: Int, bitrate: Int, fps: Float): String {
    val size = when {
        width > 0 && height > 0 -> "${width}×${height}"
        height > 0 -> "${height}p"
        else -> "Video"
    }
    val fpsPart = if (fps > 0f) String.format(Locale.US, " · %.0ffps", fps) else ""
    return "$size · ${formatTrackBitrate(bitrate)}$fpsPart"
}

/** Supported video tracks of a stream, lowest resolution first. */
internal fun videoTrackOptions(tracks: Tracks?): List<VideoTrackOption> {
    val options = mutableListOf<VideoTrackOption>()
    tracks?.groups.orEmpty()
        .filter { it.type == C.TRACK_TYPE_VIDEO }
        .forEachIndexed { groupIndex, group ->
            for (index in 0 until group.length) {
                if (!group.isTrackSupported(index)) continue
                val format = group.getTrackFormat(index)
                options += VideoTrackOption(
                    id = "${groupIndex}_$index",
                    label = videoTrackLabel(
                        format.width, format.height, format.bitrate, format.frameRate
                    ),
                    height = format.height,
                    bitrate = format.bitrate,
                    fps = format.frameRate,
                    group = group.mediaTrackGroup,
                    trackIndex = index,
                    selected = group.isTrackSelected(index)
                )
            }
        }
    return options.sortedWith(
        compareBy<VideoTrackOption> { it.height }
            .thenBy { it.bitrate }
            .thenBy { it.id }
    )
}

/** Presets the stream can show, in cycle order, without exceeding [qualityLimit]. */
internal fun availableQualityPresets(
    heights: Collection<Int>,
    qualityLimit: QualityLimit = QualityLimit.OFF
): List<StreamQualityPreset> {
    if (heights.isEmpty()) return listOf(StreamQualityPreset.AUTO)
    return buildList {
        add(StreamQualityPreset.AUTO)
        if (heights.any { it >= 1080 }) add(StreamQualityPreset.FHD)
        if (heights.any { it in 720..1079 }) add(StreamQualityPreset.HD)
        if (heights.any { it in 1..719 }) add(StreamQualityPreset.SD)
    }.filter { preset ->
        preset == StreamQualityPreset.AUTO || !qualityLimit.excludes(preset.maxHeight)
    }
}

/** Presets the running player can actually cycle through right now. */
internal fun getAvailableQualityPresets(player: ExoPlayer): List<StreamQualityPreset> =
    availableQualityPresets(videoTrackHeights(player.currentTracks))

/** Presets offered for a track snapshot under the configured quality ceiling. */
internal fun getAvailableQualityPresets(
    tracks: Tracks?,
    qualityLimit: QualityLimit = QualityLimit.OFF
): List<StreamQualityPreset> =
    availableQualityPresets(videoTrackHeights(tracks), qualityLimit)

/**
 * Presets a native engine can try on an adaptive stream. VLC and MPV expose
 * only the active video track, so the full ladder is offered up to the
 * configured quality limit instead of inferring it from the track snapshot.
 */
internal fun nativeQualityPresets(
    qualityLimit: QualityLimit = QualityLimit.OFF
): List<StreamQualityPreset> = StreamQualityPreset.entries.filter { preset ->
    preset == StreamQualityPreset.AUTO || !qualityLimit.excludes(preset.maxHeight)
}

/**
 * Video size ceiling for VLC: the preset combined with the settings resolution
 * cap. VLC reads it as constructor options, so a preset change rebuilds VLC.
 */
internal fun nativeVlcResolution(
    profile: PlaybackProfile,
    preset: StreamQualityPreset
): ResolutionCap {
    val width = minOf(profile.maxResolution.maxWidth, preset.maxWidth)
    val height = minOf(
        profile.maxResolution.maxHeight.takeIf { it > 0 } ?: Int.MAX_VALUE,
        preset.maxHeight
    )
    return ResolutionCap(width, height)
}

/**
 * MPV's `--hls-bitrate` ceiling with a preset added. MPV picks one HLS
 * rendition instead of running ABR, so a preset maps to the same bitrate steps
 * as the quality limit; the lowest ceiling wins and null leaves MPV at max.
 */
internal fun nativeMpvHlsBitrate(
    profile: PlaybackProfile,
    preset: StreamQualityPreset
): String? {
    val presetCap = preset.targetBitrateBps.takeIf { it > 0 }?.toLong()
    val explicitCap = preset.maxBitrate.takeIf { it != Int.MAX_VALUE }?.toLong()
    return listOfNotNull(
        profile.mpvHlsBitrate?.toLongOrNull(),
        presetCap,
        explicitCap
    ).minOrNull()?.toString()
}

/** The next preset in the available cycle; a stale current preset starts at the top. */
internal fun nextQualityPreset(
    available: List<StreamQualityPreset>,
    current: StreamQualityPreset
): StreamQualityPreset {
    if (available.isEmpty()) return StreamQualityPreset.AUTO
    val currentIndex = available.indexOf(current)
    val nextIndex = if (currentIndex < 0) 0 else (currentIndex + 1) % available.size
    return available[nextIndex]
}

/**
 * The saved preset when the current stream offers it, otherwise AUTO. The saved
 * setting stays untouched, so it applies again on a stream that offers it.
 */
internal fun effectiveQualityPreset(
    saved: StreamQualityPreset,
    available: List<StreamQualityPreset>
): StreamQualityPreset =
    if (saved in available) saved else StreamQualityPreset.AUTO

/** What one OK press on the OSD Quality pill does. */
internal enum class QualityPillAction {
    /** Switch to the next source that carries another resolution. */
    CYCLE_SOURCE,
    /** Apply the next stream quality limit preset. */
    CYCLE_PRESET,
    /** Nothing to change: keep the empty panel closed. */
    NONE
}

/**
 * The OSD Quality pill press action. A selected stream limit (a fixed preset)
 * keeps the pill on the preset cycle even on a VOD title with several sources,
 * so the next press changes the stream quality instead of the source. Live and
 * adaptive single-source streams cycle presets. A multi-source VOD title with
 * no selected limit keeps cycling source quality.
 */
internal fun qualityPillAction(
    isLive: Boolean,
    sourceChoiceCount: Int,
    presetSupported: Boolean,
    presetSelected: Boolean
): QualityPillAction = when {
    presetSupported && (presetSelected || isLive || sourceChoiceCount < 2) ->
        QualityPillAction.CYCLE_PRESET
    !isLive && sourceChoiceCount >= 2 -> QualityPillAction.CYCLE_SOURCE
    else -> QualityPillAction.NONE
}

/**
 * Applies a preset cap to the running ExoPlayer. AUTO restores the uncapped
 * ceiling; a fixed preset caps the video track and leaves ABR in control under
 * that cap, so a slow line can still step below the chosen quality.
 */
internal fun applyStreamQuality(player: ExoPlayer, preset: StreamQualityPreset) {
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setMaxVideoSize(preset.maxWidth, preset.maxHeight)
        .setMaxVideoBitrate(preset.maxBitrate)
        .build()
}

/**
 * Cycles to the next preset. With a [profile], the combined ceiling (preset
 * plus quality limit, bandwidth cap, dropped-frame cap and live anti-burst cap)
 * is applied at once, so cycling back to AUTO never briefly lifts the app's own
 * limits.
 */
internal fun cycleStreamQuality(
    player: ExoPlayer,
    current: StreamQualityPreset,
    available: List<StreamQualityPreset> = getAvailableQualityPresets(player),
    profile: PlaybackProfile? = null,
    droppedFrameCapHeight: Int = 0,
    antiBurstCapBps: Int = Int.MAX_VALUE
): StreamQualityPreset {
    val next = nextQualityPreset(available, current)
    if (profile != null) {
        applyVideoCeiling(
            player,
            effectiveVideoCeiling(next, profile, droppedFrameCapHeight, antiBurstCapBps)
        )
    } else {
        applyStreamQuality(player, next)
    }
    return next
}

/** The effective video ceiling from the quick preset and the app's own caps. */
internal data class VideoCeiling(
    val maxWidth: Int,
    val maxHeight: Int,
    val maxBitrate: Int,
    val forceHighest: Boolean
)

internal fun effectiveVideoCeiling(
    preset: StreamQualityPreset,
    profile: PlaybackProfile,
    droppedFrameCapHeight: Int = 0,
    antiBurstCapBps: Int = Int.MAX_VALUE
): VideoCeiling {
    val cap = profile.maxResolution
    val maxWidth = minOf(cap.maxWidth, preset.maxWidth)
    val maxHeight = listOf(
        cap.maxHeight.takeIf { it > 0 } ?: Int.MAX_VALUE,
        preset.maxHeight,
        droppedFrameCapHeight.takeIf { it > 0 } ?: Int.MAX_VALUE
    ).minOrNull() ?: Int.MAX_VALUE
    // AUTO lets the live guard cap freely. A fixed preset keeps the guard at or
    // above its target bitrate, so it never forces the stream below the quality
    // picked on the Quality pill; ABR can still step down on a slow line.
    val guardCap = antiBurstCapBps.takeIf { it > 0 } ?: Int.MAX_VALUE
    val guardedBitrate = if (preset.targetBitrateBps > 0) {
        maxOf(guardCap, preset.targetBitrateBps)
    } else {
        guardCap
    }
    val maxBitrate = listOf(
        profile.bandwidthCap.bitsPerSecond.takeIf { it > 0 } ?: Int.MAX_VALUE,
        preset.maxBitrate,
        guardedBitrate
    ).minOrNull() ?: Int.MAX_VALUE
    return VideoCeiling(
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        maxBitrate = maxBitrate,
        // Only the ABR setting may pin the highest rendition; a fixed quality
        // preset caps the ladder and leaves ABR free to step below it.
        forceHighest = !profile.abr
    )
}

/** Writes a computed ceiling to the running player in one update. */
internal fun applyVideoCeiling(player: ExoPlayer, ceiling: VideoCeiling) {
    val updated = player.trackSelectionParameters.buildUpon()
        .setMaxVideoSize(ceiling.maxWidth, ceiling.maxHeight)
        .setMaxVideoBitrate(ceiling.maxBitrate)
        .setForceHighestSupportedBitrate(ceiling.forceHighest)
        .build()
    if (updated != player.trackSelectionParameters) {
        player.trackSelectionParameters = updated
    }
}

private val QUALITY_PATTERN = Regex(
    "(?i)\\b(8k|4k|4320p|2160p|1440p|1080p|720p|576p|540p|480p|360p|240p)\\b"
)

/** Quality tier named in a source's label, or null when it carries no tag. */
internal fun qualityOf(option: PlaybackOption): String? {
    // The parsed stream metadata already scanned name and title, so it also
    // catches tiers the display label dropped when it was shortened.
    option.meta.quality.takeIf { it.isNotBlank() }?.let {
        return when (it) {
            "8K" -> "8K"
            "4K" -> "4K"
            "SD" -> "480p"
            else -> it
        }
    }
    val raw = QUALITY_PATTERN.find(option.name)?.value?.lowercase() ?: return null
    return when (raw) {
        "8k", "4320p" -> "8K"
        "4k", "2160p" -> "4K"
        else -> raw
    }
}

internal fun qualityHeight(label: String): Int = when (label) {
    "8K" -> 4320
    "4K" -> 2160
    else -> label.removeSuffix("p").toIntOrNull() ?: 0
}

/**
 * Drops sources above the configured tier; the tier itself still plays. Sources
 * without a quality tag are kept because there is nothing to compare. When
 * every source is above the tier the full list comes back, so a title never
 * becomes unplayable.
 */
internal fun excludeHighQualitySources(
    options: List<PlaybackOption>,
    limit: QualityLimit
): List<PlaybackOption> {
    if (limit.cutoffHeight == 0) return options
    val kept = options.filter { option ->
        val height = qualityOf(option)?.let(::qualityHeight) ?: 0
        height <= 0 || !limit.excludes(height)
    }
    return kept.ifEmpty { options }
}

private val SIZE_TAG = Regex("(?i)(\\d+(?:[.,]\\d+)?)\\s*(tib|tb|gib|gb|mib|mb)\\b")

/**
 * Stated file size of a source in bytes, or 0 when the addon published none.
 * Only the first token counts because the card may join duplicate estimates.
 */
internal fun sourceSizeBytes(option: PlaybackOption): Long {
    val match = SIZE_TAG.find(option.meta.size) ?: return 0L
    val value = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return 0L
    val unit = when (match.groupValues[2].lowercase()) {
        "tb", "tib" -> 1_000_000_000_000.0
        "gb", "gib" -> 1_000_000_000.0
        else -> 1_000_000.0
    }
    return (value * unit).toLong()
}

/**
 * Drops addon sources heavier than the configured file-size cap. Callers pass
 * Stremio addon VOD sources only, so catalog, direct URL and live sources are
 * never capped. Sources without a stated size are kept because there is
 * nothing to compare. When every source is above the cap, [fallbackWhenEmpty]
 * decides whether the full list comes back: true only when no other playable
 * source exists, so a title never becomes unplayable.
 */
internal fun excludeOversizedSources(
    options: List<PlaybackOption>,
    limit: SourceSizeLimit,
    fallbackWhenEmpty: Boolean = true
): List<PlaybackOption> {
    if (limit.maxBytes == 0L) return options
    val kept = options.filter { option ->
        val bytes = sourceSizeBytes(option)
        bytes <= 0L || !limit.excludes(bytes)
    }
    return if (kept.isEmpty() && fallbackWhenEmpty) options else kept
}
