package com.streamline.cinema.ui.player

import com.streamline.cinema.data.AppSettings
import com.streamline.cinema.data.BandwidthCap
import com.streamline.cinema.data.BufferTier
import com.streamline.cinema.data.DecoderType
import com.streamline.cinema.data.PlaybackEngine
import com.streamline.cinema.data.QualityLimit

/**
 * Everything a playback start reads, resolved once from Settings and the
 * device instead of each consumer re-deriving it.
 *
 * The split matters: [rebuildKey] names the fields a running player cannot
 * absorb (engine, decoder, renderer chain, load control), while the remaining
 * live-class fields are pushed into the existing instance through the track
 * selector or the data source factories. [maxResolution] is live-class for
 * Media3 and constructor-time for VLC, whose adaptive module reads it as a
 * libVLC option. Settings shows the same resolved values the player receives,
 * so "picked" and "in effect" cannot drift.
 */
internal data class PlaybackProfile(
    val engine: PlaybackEngine,
    val decoder: DecoderType,
    val adaptive: Boolean,
    val live: Boolean,
    val downmixStereo: Boolean,
    val normalizeVolume: Boolean,
    val amlogicFix: Boolean,
    val window: BufferWindow,
    val byteBudget: ByteBudget?,
    val native: NativeCache,
    val abr: Boolean,
    val bandwidthCap: BandwidthCap,
    val qualityLimit: QualityLimit,
    val maxResolution: ResolutionCap,
    val segmentRetries: Int,
    val userAgent: String,
    val headers: Map<String, String>
) {
    /**
     * What a rebuild is allowed to depend on. Each engine lists only the
     * settings it reads: Media3 takes the decoder, audio chain, load window and
     * byte budget; VLC takes its adaptive cache, ABR mode and resolution cap;
     * MPV takes its cache, byte budget, user agent and headers. A setting the
     * running engine ignores never rebuilds it. [adaptive] is derived from the
     * URL, not Settings, and the window already encodes it.
     */
    val rebuildKey: List<Any?> = buildList {
        add(engine)
        add(amlogicFix)
        when (engine) {
            PlaybackEngine.VLC -> {
                add(native)
                add(byteBudget)
                add(bandwidthCap)
                add(abr)
                add(maxResolution)
                add(userAgent)
                add(headers)
            }
            PlaybackEngine.MPV -> {
                add(native)
                add(byteBudget)
                add(window.backBufferMs)
                add(mpvHlsBitrate)
                add(userAgent)
                add(headers)
            }
            else -> {
                add(decoder)
                add(downmixStereo)
                add(normalizeVolume)
                add(live)
                add(window)
                add(byteBudget)
            }
        }
    }

    val memoryBounded: Boolean get() = byteBudget != null

    /** MPV's HLS rendition ceiling, or null to keep MPV's default (max). */
    val mpvHlsBitrate: String? get() = mpvHlsBitrateCap(bandwidthCap, qualityLimit, amlogicFix)
}

/**
 * The selector's video ceiling. The source-quality setting picks the height and
 * the tier plus everything below it play; the width follows the widest common
 * rendition at that height so an ultrawide master is not excluded by its width
 * alone. With the limit off the ceiling is 8K, the highest tier the source
 * labels detect.
 */
internal data class ResolutionCap(val maxWidth: Int, val maxHeight: Int)

internal const val SELECTOR_MAX_WIDTH = 7680
internal const val SELECTOR_MAX_HEIGHT = 4320

/** Media read retries before the stream error policy gives up. */
internal const val SEGMENT_RETRIES = 4

internal fun resolutionCap(limit: QualityLimit): ResolutionCap {
    val height = if (limit.cutoffHeight > 0) {
        minOf(limit.cutoffHeight, SELECTOR_MAX_HEIGHT)
    } else {
        SELECTOR_MAX_HEIGHT
    }
    return ResolutionCap(widthFor(height), height)
}

private fun widthFor(height: Int): Int = when {
    height >= SELECTOR_MAX_HEIGHT -> SELECTOR_MAX_WIDTH
    height >= 2160 -> 4096
    height >= 1080 -> 2560
    height >= 720 -> 1920
    else -> 854
}

/**
 * Resolves the profile for one playback start. [tier]/[lowLatency]/
 * [highCapacityVod] are separate from [settings] so the player can pass the
 * settled buffer selection while the Settings UI passes the live values.
 * [forceBuiltIn] covers the native-engine fallback: the profile then names the
 * engine that will actually run, so its rebuild key stays truthful.
 * [forceEngine] is the source-class override (UDP/RTSP-style feeds that only
 * libVLC can open); it applies only when the fallback is not already pinning
 * the built-in player, and only when the configured engine is not External.
 * [live] only changes the adaptive fast-start window: live keeps the low-latency
 * gates, HLS/DASH VOD takes the file-class headroom.
 * [maxMemoryBytes] is injectable so tests resolve the same budget on any host.
 * [totalRamBytes] is the device's physical RAM (see `DeviceProfile.totalRamBytes`):
 * a 1–2 GB box gets an explicit 128 MiB byte cap, while a roomier device leaves
 * the byte cap off for VOD (a target above any allocatable buffer) so the time
 * window is the only limit. Live on a roomy device gets a heap-aware 192 MiB
 * cap, because a 60 s window at 4K bitrates can hold hundreds of megabytes.
 */
internal fun playbackProfile(
    settings: AppSettings,
    decoder: DecoderType,
    adaptive: Boolean,
    lowRam: Boolean,
    tier: BufferTier = settings.bufferTier,
    lowLatency: Boolean = settings.lowLatency,
    highCapacityVod: Boolean = settings.highCapacityBuffer,
    headers: Map<String, String> = emptyMap(),
    forceBuiltIn: Boolean = false,
    forceEngine: PlaybackEngine? = null,
    maxMemoryBytes: Long = Runtime.getRuntime().maxMemory(),
    totalRamBytes: Long = Long.MAX_VALUE,
    live: Boolean = false
): PlaybackProfile = PlaybackProfile(
    engine = when {
        forceBuiltIn -> PlaybackEngine.BUILT_IN
        forceEngine != null -> forceEngine
        else -> settings.playbackEngine
    },
    decoder = decoder,
    adaptive = adaptive,
    live = live,
    downmixStereo = settings.forceStereoDownmix,
    normalizeVolume = settings.normalizeVolume,
    amlogicFix = settings.amlogicFix,
    window = bufferWindow(tier, adaptive, lowLatency, lowRam, highCapacityVod, live),
    byteBudget = resolveByteBudget(adaptive, lowRam, maxMemoryBytes, totalRamBytes, live),
    native = nativeCache(tier, highCapacityVod = highCapacityVod && !adaptive, live = live),
    abr = settings.abrEnabled,
    bandwidthCap = settings.bandwidthCap,
    qualityLimit = settings.qualityLimit,
    maxResolution = resolutionCap(settings.qualityLimit),
    segmentRetries = SEGMENT_RETRIES,
    userAgent = settings.userAgentString,
    headers = headers
)

/**
 * Low-RAM devices keep their small heap-clamped presets. A 1–2 GB box that
 * the system does not mark low-RAM gets a generous explicit 128 MiB cap, so
 * Media3 cannot silently stop short of the 30–60 s window on a tight heap.
 * Roomy devices get no byte budget for VOD: the loader receives
 * `UNBOUNDED_BUFFER_BYTES` (`Int.MAX_VALUE`, because Media3's `C.LENGTH_UNSET`
 * still calculates a track-based target) and time-based buffering is the only
 * limit. Room live gets the 192 MiB heap-aware cap so a 4K feed cannot use
 * the whole heap in its 60 s window.
 */
private fun resolveByteBudget(
    adaptive: Boolean,
    lowRam: Boolean,
    maxMemoryBytes: Long,
    totalRamBytes: Long,
    live: Boolean
): ByteBudget? = when {
    lowRam -> byteBudget(
        presetBytes = if (adaptive) {
            LOW_RAM_ADAPTIVE_BUFFER_BYTES
        } else {
            LOW_RAM_PROGRESSIVE_BUFFER_BYTES
        },
        maxMemoryBytes = maxMemoryBytes,
        heapDivisor = LOW_RAM_HEAP_DIVISOR
    )
    isTightRam(totalRamBytes) -> byteBudget(
        presetBytes = TIGHT_RAM_BUFFER_BYTES,
        maxMemoryBytes = maxMemoryBytes,
        heapDivisor = TIGHT_RAM_HEAP_DIVISOR
    )
    live -> byteBudget(
        presetBytes = ROOMY_LIVE_BUFFER_BYTES,
        maxMemoryBytes = maxMemoryBytes,
        heapDivisor = ROOMY_LIVE_HEAP_DIVISOR
    )
    else -> null
}

/** The resolved buffer row for Settings and the stats panel. */
internal fun describeBuffer(profile: PlaybackProfile): String {
    // The window and the byte budget are planned together, so report the window
    // the loader will actually be built with, not the tier's request.
    val window = planBuffer(
        profile.window,
        profile.byteBudget,
        profile.bandwidthCap.bitsPerSecond
    ).window
    val forward = if (window.minBufferMs == window.maxBufferMs) {
        "window ${seconds(window.minBufferMs)} s"
    } else {
        "min ${seconds(window.minBufferMs)} s · max ${seconds(window.maxBufferMs)} s"
    }
    return "$forward · start ${seconds(window.bufferForPlaybackMs)} s · " +
        "re-buffer ${seconds(window.bufferForPlaybackAfterRebufferMs)} s"
}

/** The byte cap actually handed to the loader, or "unbounded". */
internal fun describeMemoryBudget(profile: PlaybackProfile): String =
    profile.byteBudget?.let(::describeByteBudget) ?: "unbounded (time-prioritised)"

internal fun describeNativeCache(profile: PlaybackProfile): String =
    "${profile.native.mpvCacheSeconds} s MPV · ${seconds(profile.native.vlcCachingMs)} s VLC"
