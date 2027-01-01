package com.streamline.cinema.ui.player

import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator
import com.streamline.cinema.data.BandwidthCap
import com.streamline.cinema.data.BufferTier
import com.streamline.cinema.data.QualityLimit
import java.util.Locale

/**
 * The DefaultLoadControl values a playback start needs. Low-RAM devices use a
 * fixed window (min == max) and a byte budget instead of a long one.
 */
internal data class BufferWindow(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val backBufferMs: Int = 0,
    val retainBackBufferFromKeyframe: Boolean = false,
    val prioritizeTimeOverSizeThresholds: Boolean = true
)

// VOD playback gates. The start gate waits for 3.5 s of media before the first
// frame, which is what separates a steady open from a stuttering one at 1080p.
// The re-buffer gate waits for 8 s once playback has stalled, so a link that
// dips keeps a continuous picture instead of oscillating in and out of
// buffering. Media3 1.11's own defaults are 1 s / 2 s; both stay well inside
// the 15 s balanced window. Kept as literals so the mapping is testable without
// loading Media3 on the JVM.
private const val START_MS = 3_500
private const val REBUFFER_MS = 8_000

// Live IPTV (HLS .m3u8 and TS .ts) anti-burst profile: a deep 15–60 s forward
// window rides out a bursty line without draining the buffer, with a 1.5 s
// start gate for fast zapping and an 8 s re-buffer gate so a recovery waits
// for a real cushion instead of oscillating into micro-stutters. No rewind
// tail: live streams do not use rewind.
internal const val LIVE_MIN_BUFFER_MS = 15_000
internal const val LIVE_MAX_BUFFER_MS = LIVE_ANTI_BURST_MAX_BUFFER_MS
private const val LIVE_START_MS = 1_500
private const val LIVE_REBUFFER_MS = 8_000

internal val LIVE_IPTV_WINDOW = BufferWindow(
    minBufferMs = LIVE_MIN_BUFFER_MS,
    maxBufferMs = LIVE_MAX_BUFFER_MS,
    bufferForPlaybackMs = LIVE_START_MS,
    bufferForPlaybackAfterRebufferMs = LIVE_REBUFFER_MS,
    backBufferMs = 0,
    retainBackBufferFromKeyframe = false,
    prioritizeTimeOverSizeThresholds = true
)

// VOD-tuned DefaultLoadControl: a deeper forward window and longer re-buffer
// cushion than live, with a short rewind tail kept from keyframes for smooth
// short seeks. These values are the BALANCED VOD default.
internal const val VOD_MIN_BUFFER_MS = 15_000
internal const val VOD_MAX_BUFFER_MS = 50_000
internal const val VOD_START_MS = 2_500
internal const val VOD_REBUFFER_MS = 5_000
internal const val VOD_BACK_BUFFER_MS = 15_000

// Hard RAM ceilings for the low-RAM load control. Seconds are not a memory
// bound: the same window holds four times the bytes at 4K, so the loader is
// capped by bytes and the resolver below clamps the preset to the device heap.
internal const val LOW_RAM_ADAPTIVE_BUFFER_BYTES = 16L * 1024 * 1024
internal const val LOW_RAM_PROGRESSIVE_BUFFER_BYTES = 24L * 1024 * 1024

// Tight-RAM boxes (1–2 GB total RAM that the system does not mark low-RAM)
// keep a generous explicit byte ceiling instead of leaving the loader
// unbounded: time alone can otherwise grow past the RAM budget at high
// bitrates. On a non-low-RAM device (memoryClass > 256) the half-heap divisor
// never bites the 128 MiB preset, so the cap is not cut short. Roomy devices
// get no byte cap for VOD, where the time window is the only limit.
// Live is different: its 60 s window at 4K/50 Mbps would hold about 375 MB of
// heap. A live byte cap keeps the full 60 s at 1080p and at 4K up to about
// 26 Mbps, and stops the loader at 192 MiB above that. The half-heap divisor
// lowers the cap on small heaps (a 256 MiB heap holds 128 MiB of it).
internal const val TIGHT_RAM_BUFFER_BYTES = 128L * 1024 * 1024
internal const val ROOMY_LIVE_BUFFER_BYTES = 192L * 1024 * 1024
internal const val TIGHT_RAM_MAX_TOTAL_BYTES = 2L * 1024 * 1024 * 1024
internal const val ROOMY_LIVE_HEAP_DIVISOR = 2
internal const val TIGHT_RAM_HEAP_DIVISOR = 2
internal const val LOW_RAM_HEAP_DIVISOR = 16

/** A box reported as 1–2 GB total RAM that is not handled as low-RAM. */
internal fun isTightRam(totalRamBytes: Long): Boolean =
    totalRamBytes > 0L && totalRamBytes <= TIGHT_RAM_MAX_TOTAL_BYTES

// Media3's C.LENGTH_UNSET does not remove the byte target: DefaultLoadControl
// calculates one from the selected tracks (about 137.5 MiB for video + audio,
// capped at ~200 MiB), which at high bitrates stops the loader before 30–60 s.
// A target above any buffer Media3 can allocate lets the time window govern.
internal const val UNBOUNDED_BUFFER_BYTES = Int.MAX_VALUE

internal val VOD_TUNED_WINDOW = BufferWindow(
    minBufferMs = VOD_MIN_BUFFER_MS,
    maxBufferMs = VOD_MAX_BUFFER_MS,
    bufferForPlaybackMs = VOD_START_MS,
    bufferForPlaybackAfterRebufferMs = VOD_REBUFFER_MS,
    backBufferMs = VOD_BACK_BUFFER_MS,
    retainBackBufferFromKeyframe = true,
    prioritizeTimeOverSizeThresholds = true
)

/**
 * The window the "High-capacity buffering" switch requests on MP4/MKV: a 30 s
 * fill before playback may start, 90 s of forward buffer to ride out a line
 * that dips, a 2.5 s start gate and an 8 s re-buffer gate.
 */
internal val HIGH_CAPACITY_VOD_WINDOW = BufferWindow(
    minBufferMs = 30_000,
    maxBufferMs = 90_000,
    bufferForPlaybackMs = VOD_START_MS,
    bufferForPlaybackAfterRebufferMs = 8_000,
    backBufferMs = 30_000,
    retainBackBufferFromKeyframe = true,
    prioritizeTimeOverSizeThresholds = true
)

/**
 * [live] selects the Live IPTV (HLS .m3u8 and TS .ts) profile first, whatever
 * the VOD tier and the high-capacity switch say:
 *  - normal RAM uses [LIVE_IPTV_WINDOW] (15–60 s, 1.5 s start, 8 s re-buffer)
 *    for live HLS and live TS, with two exceptions:
 *      - adaptive LEAN live keeps its shorter 10–30 s window with 2 s / 6 s
 *        gates for weak lines;
 *      - adaptive live with fast start off keeps the full 15–60 s window
 *        with the 3.5 s / 8 s gates.
 *  - low-RAM live uses [LIVE_IPTV_WINDOW] with time priority off, so the byte
 *    budget binds and [planBuffer] shortens the window to what fits.
 *  - every live window keeps a 0 s back buffer: live streams do not use rewind.
 *
 * For VOD, the tier moves the forward window and the back buffer; the start
 * and re-buffer gates come from [START_MS], [REBUFFER_MS] or
 * [VOD_TUNED_WINDOW].
 *
 * [highCapacityVod] requests the progressive MP4/MKV window
 * [HIGH_CAPACITY_VOD_WINDOW] whatever the tier says, including on the low-RAM
 * profile. It is a request, not a promise: the loader stops at
 * `setTargetBufferBytes`, so on a box whose budget holds fewer than 50 s the
 * window would never fill. `planBuffer` shortens it to the seconds the budget
 * actually holds and drops the back buffer, and the build log says so.
 */
internal fun bufferWindow(
    tier: BufferTier,
    adaptive: Boolean,
    lowLatency: Boolean,
    lowRam: Boolean,
    highCapacityVod: Boolean = false,
    live: Boolean = false
): BufferWindow {
    // Live IPTV (HLS .m3u8 and TS .ts): keep a short fast-zap window and drop
    // the rewind tail in every branch, including LEAN, low-RAM and TS links.
    if (live) {
        return when {
            lowRam -> LIVE_IPTV_WINDOW.copy(prioritizeTimeOverSizeThresholds = false)
            adaptive && tier == BufferTier.LEAN ->
                BufferWindow(10_000, 30_000, 2_000, 6_000, 0)
            adaptive && !lowLatency ->
                // Relaxed live keeps the deep live window, not the VOD one,
                // and still no rewind tail.
                BufferWindow(15_000, LIVE_MAX_BUFFER_MS, START_MS, LIVE_REBUFFER_MS)
            else -> LIVE_IPTV_WINDOW
        }
    }
    if (!adaptive && highCapacityVod) return HIGH_CAPACITY_VOD_WINDOW
    if (lowRam) {
        val fixed = when {
            adaptive -> when (tier) {
                BufferTier.LEAN -> 5_000
                BufferTier.BALANCED -> if (lowLatency) 8_000 else 12_000
                BufferTier.GENEROUS -> 16_000
            }
            else -> when (tier) {
                BufferTier.LEAN -> 10_000
                BufferTier.BALANCED -> 20_000
                BufferTier.GENEROUS -> 30_000
            }
        }
        val back = when {
            adaptive -> when (tier) {
                BufferTier.LEAN -> 10_000
                BufferTier.BALANCED -> 20_000
                BufferTier.GENEROUS -> 30_000
            }
            else -> when (tier) {
                BufferTier.LEAN -> 20_000
                BufferTier.BALANCED -> 40_000
                BufferTier.GENEROUS -> 60_000
            }
        }
        // A lean fixed window can be shorter than the 8 s re-buffer gate, and
        // DefaultLoadControl rejects a gate above minBufferMs, so both gates are
        // clamped to the window the budget can actually hold.
        return BufferWindow(
            fixed,
            fixed,
            minOf(START_MS, fixed),
            minOf(REBUFFER_MS, fixed),
            back,
            retainBackBufferFromKeyframe = false,
            prioritizeTimeOverSizeThresholds = false
        )
    }
    if (adaptive) {
        return when (tier) {
            BufferTier.LEAN -> BufferWindow(2_000, 15_000, 1_000, 2_000, 10_000)
            BufferTier.BALANCED -> VOD_TUNED_WINDOW
            BufferTier.GENEROUS -> BufferWindow(
                45_000,
                90_000,
                VOD_START_MS,
                VOD_REBUFFER_MS,
                30_000,
                retainBackBufferFromKeyframe = true
            )
        }
    }
    return when (tier) {
        BufferTier.LEAN -> BufferWindow(10_000, 30_000, 3_000, 6_000, 10_000)
        BufferTier.BALANCED -> VOD_TUNED_WINDOW
        BufferTier.GENEROUS -> BufferWindow(
            45_000,
            90_000,
            VOD_START_MS,
            VOD_REBUFFER_MS,
            30_000,
            retainBackBufferFromKeyframe = true
        )
    }
}

/**
 * The native engines keep their own caches instead of DefaultLoadControl, so
 * the tier has to be mapped onto them as well: MPV holds `cache-secs`, libVLC
 * its network/file/live pre-roll. VOD is deeper than live on every tier, and
 * the high-capacity switch deepens both caches for progressive VOD too.
 */
internal data class NativeCache(
    val mpvCacheSeconds: Int,
    val vlcCachingMs: Int
)

internal fun nativeCache(
    tier: BufferTier,
    highCapacityVod: Boolean = false,
    live: Boolean = false
): NativeCache = when {
    // VOD keeps a longer cache than live on both native engines, matching the
    // deeper Media3 VOD window. Live ignores the MP4/MKV-only high-capacity
    // switch and keeps its shorter live cache.
    live -> when (tier) {
        BufferTier.LEAN -> NativeCache(mpvCacheSeconds = 8, vlcCachingMs = 2_000)
        BufferTier.BALANCED -> NativeCache(mpvCacheSeconds = 15, vlcCachingMs = 4_000)
        BufferTier.GENEROUS -> NativeCache(mpvCacheSeconds = 25, vlcCachingMs = 8_000)
    }
    highCapacityVod -> NativeCache(mpvCacheSeconds = 60, vlcCachingMs = 12_000)
    else -> when (tier) {
        BufferTier.LEAN -> NativeCache(mpvCacheSeconds = 12, vlcCachingMs = 2_500)
        BufferTier.BALANCED -> NativeCache(mpvCacheSeconds = 30, vlcCachingMs = 8_000)
        BufferTier.GENEROUS -> NativeCache(mpvCacheSeconds = 45, vlcCachingMs = 12_000)
    }
}

/**
 * MPV's `--hls-bitrate` takes the highest HLS rendition at or below a bitrate.
 * The bandwidth cap is already a bitrate; the quality limit maps to the same
 * rough bitrate steps Settings shows for the cap. When both are set the lower
 * wins, and null leaves MPV's default (max).
 */
internal fun mpvHlsBitrateCap(
    bandwidthCap: BandwidthCap,
    qualityLimit: QualityLimit,
    amlogicFix: Boolean = false
): String? {
    val bandwidth = bandwidthCap.bitsPerSecond.takeIf { it > 0 }?.toLong()
    val quality = when (qualityLimit) {
        QualityLimit.OFF -> null
        QualityLimit.Q4K -> 20_000_000L
        QualityLimit.Q1080 -> 10_000_000L
        QualityLimit.Q720 -> 5_000_000L
        QualityLimit.Q480 -> 2_000_000L
    }
    // MPV has no ABR loop; hls-bitrate picks one rendition from the ladder.
    // Amlogic TV boxes can saturate decoder/network throughput on a 4K stream,
    // so the hardware fix also applies a conservative 1080p-class ceiling.
    val amlogic = if (amlogicFix) 10_000_000L else null
    return listOfNotNull(bandwidth, quality, amlogic).minOrNull()?.toString()
}

/**
 * LibVLC has no native byte-cache limit. Its time-based network cache is
 * therefore clamped to the bytes a ByteBudget can hold at [bitrateBps] (or the
 * 20 Mbps reference when no cap is set), so a 4K feed cannot hold several times
 * more RAM than a 480p feed for the same cache setting.
 */
internal fun vlcCachingMsForBudget(
    cachingMs: Int,
    budget: ByteBudget?,
    bitrateBps: Long = REFERENCE_BITRATE_BPS
): Int {
    if (budget == null) return cachingMs
    val bps = bitrateBps.takeIf { it > 0L } ?: REFERENCE_BITRATE_BPS
    val fittingMs = (budget.effectiveBytes * 8_000L / bps).coerceAtLeast(250L)
    return minOf(cachingMs.toLong(), fittingMs).toInt()
}

/** One-line summary for Settings, e.g. "10 s MPV · 1.5 s VLC". */
internal fun describeNativeCache(
    tier: BufferTier,
    highCapacityVod: Boolean = false,
    live: Boolean = false
): String {
    val cache = nativeCache(tier, highCapacityVod, live)
    return "${cache.mpvCacheSeconds} s MPV · ${seconds(cache.vlcCachingMs)} s VLC"
}

internal const val BYTE_BUDGET_HEAP_DIVISOR = 16

/**
 * The loader's byte ceiling. A preset is a wish, not a promise: the budget is
 * capped at a share of the process heap, because Media3 counts every
 * allocation against it and a preset larger than that share leaves a 32-bit
 * box without room for codecs and UI. The effective value is what the load
 * control receives; [clamped] records that the preset was not honoured.
 */
internal data class ByteBudget(
    val presetBytes: Long,
    val effectiveBytes: Long,
    val heapLimitBytes: Long,
    val heapDivisor: Int = BYTE_BUDGET_HEAP_DIVISOR
) {
    val clamped: Boolean get() = effectiveBytes < presetBytes
}

internal fun byteBudget(
    presetBytes: Long,
    maxMemoryBytes: Long = Runtime.getRuntime().maxMemory(),
    heapDivisor: Int = BYTE_BUDGET_HEAP_DIVISOR
): ByteBudget {
    val limit = (maxMemoryBytes / heapDivisor).coerceAtLeast(1L)
    return ByteBudget(
        presetBytes = presetBytes,
        effectiveBytes = minOf(presetBytes, limit),
        heapLimitBytes = limit,
        heapDivisor = heapDivisor
    )
}

/**
 * The nominal bitrate the budget arithmetic assumes when the user set no cap.
 * It is not a guess at the stream: it converts bytes into a time bound. 20 Mbps
 * is a 1080p rendition at the top of its range; a higher tier reaches the byte
 * cap sooner, which shortens the planned window rather than overstating how
 * much memory the loader may hold.
 */
internal const val REFERENCE_BITRATE_BPS = 20_000_000L

/**
 * MPV's demuxer byte cap for [cacheSeconds]. MPV stops caching at this byte
 * count, so a cap smaller than the time window can fill leaves cache-secs
 * unreachable. Uses [REFERENCE_BITRATE_BPS] for the window size, capped by an
 * explicit byte budget so low-RAM devices still stay inside their heap share.
 */
internal fun mpvDemuxerBytes(cacheSeconds: Int, budget: ByteBudget? = null): Long =
    mpvDemuxerBytesForMs(cacheSeconds.coerceAtLeast(1) * 1_000, budget)

/** Byte cap for a rewind tail, paired with the forward cache by [mpvBackBufferBytes]. */
private fun mpvDemuxerBytesForMs(durationMs: Int, budget: ByteBudget? = null): Long {
    val windowBytes = durationMs.coerceAtLeast(1).toLong() * (REFERENCE_BITRATE_BPS / 8_000)
    return budget?.let { minOf(windowBytes, it.effectiveBytes) } ?: windowBytes
}

/**
 * MPV's VOD rewind tail. Kept to [backBufferMs] when it fits, but never more
 * than half of the forward cache, so the tail cannot starve live playback.
 */
internal fun mpvBackBufferBytes(
    cacheSeconds: Int,
    backBufferMs: Int,
    budget: ByteBudget? = null
): Long {
    val forward = mpvDemuxerBytes(cacheSeconds, budget)
    return minOf(mpvDemuxerBytesForMs(backBufferMs, budget), forward / 2)
}

/**
 * A time window paired with the byte budget that will enforce it.
 *
 * Media3 counts the back buffer against the same allocation the forward fill
 * uses, so a 120 s rewind pin on a 16 MiB budget leaves nothing for the
 * forward window. [trimmedBackBufferMs] records what had to go;
 * [windowExceedsBudget] means the requested forward window did not fit the
 * budget, in which case [window] was shortened to the seconds the budget holds
 * and the back buffer was dropped.
 */
internal data class BufferPlan(
    val window: BufferWindow,
    val budget: ByteBudget?,
    val trimmedBackBufferMs: Int,
    val windowExceedsBudget: Boolean,
    val forwardBudgetBytes: Long,
    val planningBitrateBps: Long
)

/**
 * The longest gate the forward bytes can cover at [peakBitrateBps]. The loader
 * stops at the byte target, so a gate longer than this is unreachable no
 * matter how long the player waits. Returns [plannedGateMs] when no peak is
 * known, keeping the reference plan as the fallback.
 */
internal fun reachableGateMs(
    plannedGateMs: Int,
    forwardBudgetBytes: Long,
    peakBitrateBps: Long
): Int {
    if (plannedGateMs <= 0) return plannedGateMs
    if (forwardBudgetBytes <= 0L || peakBitrateBps <= 0L) return plannedGateMs
    val fittingMs = (forwardBudgetBytes * 8_000L / peakBitrateBps).coerceAtLeast(1L)
    return minOf(plannedGateMs.toLong(), fittingMs).toInt()
}

internal fun planBuffer(
    window: BufferWindow,
    budget: ByteBudget?,
    bandwidthCapBps: Int,
    peakBitrateBps: Long = 0L
): BufferPlan {
    if (budget == null) {
        return BufferPlan(window, null, 0, false, 0L, REFERENCE_BITRATE_BPS)
    }
    // A byte budget only binds when time priority is off: with time priority
    // Media3 keeps loading past the target while the heap has room.
    val bounded = window.copy(prioritizeTimeOverSizeThresholds = false)
    // A measured peak is the real ceiling. The cap and reference are only
    // fallbacks when no playback has reported its video/audio format yet.
    val bitrateBps = peakBitrateBps.takeIf { it > 0L }
        ?: bandwidthCapBps.takeIf { it > 0 }?.toLong()
        ?: REFERENCE_BITRATE_BPS
    val bytesPerMs = (bitrateBps / 8_000).coerceAtLeast(1L)
    val forwardBytes = bounded.maxBufferMs * bytesPerMs
    val available = budget.effectiveBytes - forwardBytes
    if (available < 0) {
        // The loader stops at the byte cap, so a window larger than the budget
        // is a request it can never honour: shorten it to the seconds that fit,
        // start gates included, instead of reporting a span the buffer can't hold.
        val fittingMs = (budget.effectiveBytes / bytesPerMs).coerceAtLeast(1L).toInt()
        val fitted = bounded.copy(
            minBufferMs = minOf(bounded.minBufferMs, fittingMs),
            maxBufferMs = minOf(bounded.maxBufferMs, fittingMs),
            bufferForPlaybackMs = minOf(bounded.bufferForPlaybackMs, fittingMs),
            bufferForPlaybackAfterRebufferMs =
                minOf(bounded.bufferForPlaybackAfterRebufferMs, fittingMs),
            backBufferMs = 0
        )
        return BufferPlan(
            window = fitted,
            budget = budget,
            trimmedBackBufferMs = window.backBufferMs,
            windowExceedsBudget = true,
            forwardBudgetBytes = budget.effectiveBytes,
            planningBitrateBps = bitrateBps
        )
    }
    val retained = minOf(bounded.backBufferMs.toLong(), available / bytesPerMs).toInt()
    val forwardBudgetBytes = budget.effectiveBytes - retained * bytesPerMs
    val fitted = bounded.copy(
        backBufferMs = retained,
        bufferForPlaybackMs = reachableGateMs(
            bounded.bufferForPlaybackMs, forwardBudgetBytes, bitrateBps
        ),
        bufferForPlaybackAfterRebufferMs = reachableGateMs(
            bounded.bufferForPlaybackAfterRebufferMs, forwardBudgetBytes, bitrateBps
        )
    )
    return BufferPlan(
        window = fitted,
        budget = budget,
        trimmedBackBufferMs = window.backBufferMs - retained,
        windowExceedsBudget = false,
        forwardBudgetBytes = forwardBudgetBytes,
        planningBitrateBps = bitrateBps
    )
}

/**
 * The exact values the built-in player hands to DefaultLoadControl.Builder.
 * Built from the planned window and the resolved byte budget, so a unit test
 * can prove every buffer and load setting reaches the player.
 */
internal data class LoadControlSettings(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val targetBufferBytes: Int,
    val backBufferMs: Int,
    val retainBackBufferFromKeyframe: Boolean,
    val prioritizeTimeOverSizeThresholds: Boolean
)

internal fun loadControlSettings(
    profile: PlaybackProfile,
    plan: BufferPlan = planBuffer(
        profile.window,
        profile.byteBudget,
        profile.bandwidthCap.bitsPerSecond
    )
): LoadControlSettings = LoadControlSettings(
    minBufferMs = plan.window.minBufferMs,
    maxBufferMs = plan.window.maxBufferMs,
    bufferForPlaybackMs = plan.window.bufferForPlaybackMs,
    bufferForPlaybackAfterRebufferMs = plan.window.bufferForPlaybackAfterRebufferMs,
    targetBufferBytes = plan.budget
        ?.effectiveBytes
        ?.coerceAtMost(Int.MAX_VALUE.toLong())
        ?.toInt()
        ?: UNBOUNDED_BUFFER_BYTES,
    backBufferMs = plan.window.backBufferMs,
    retainBackBufferFromKeyframe = plan.window.retainBackBufferFromKeyframe,
    prioritizeTimeOverSizeThresholds = plan.window.prioritizeTimeOverSizeThresholds
)

/**
 * Wraps the stock load control for a bounded byte budget. DefaultLoadControl
 * fixes its gates at construction, so a low-RAM plan built from the 20 Mbps
 * reference would keep asking for a gate the byte target cannot hold when the
 * stream peaks higher. This wrapper reads the selected video and audio track
 * bitrates and lowers the start/re-buffer gate to what the forward bytes can
 * cover, without rebuilding the player.
 */
internal class PeakAwareLoadControl(
    private val base: DefaultLoadControl,
    private val forwardBudgetBytes: Long,
    private val plannedStartGateMs: Int,
    private val plannedRebufferGateMs: Int,
    private val targetBufferBytes: Int
) : LoadControl {
    @Volatile private var peakBitrateBps = 0L

    override fun onPrepared(playerId: PlayerId) {
        base.onPrepared(playerId)
    }

    override fun onTracksSelected(
        parameters: LoadControl.Parameters,
        trackGroups: TrackGroupArray,
        trackSelections: Array<ExoTrackSelection?>
    ) {
        base.onTracksSelected(parameters, trackGroups, trackSelections)
        val measured = peakSelectedBitrateBps(trackSelections)
        if (measured > peakBitrateBps) peakBitrateBps = measured
    }

    override fun onStopped(playerId: PlayerId) {
        base.onStopped(playerId)
    }

    override fun onReleased(playerId: PlayerId) {
        base.onReleased(playerId)
    }

    override fun getAllocator(playerId: PlayerId): Allocator = base.getAllocator(playerId)

    override fun getBackBufferDurationUs(playerId: PlayerId): Long =
        base.getBackBufferDurationUs(playerId)

    override fun retainBackBufferFromKeyframe(playerId: PlayerId): Boolean =
        base.retainBackBufferFromKeyframe(playerId)

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean =
        base.shouldContinueLoading(parameters)

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        val peak = peakBitrateBps
        if (peak <= 0L || forwardBudgetBytes <= 0L) {
            return base.shouldStartPlayback(parameters)
        }
        val gateMs = if (parameters.rebuffering) {
            reachableGateMs(plannedRebufferGateMs, forwardBudgetBytes, peak)
        } else {
            reachableGateMs(plannedStartGateMs, forwardBudgetBytes, peak)
        }
        var gateUs = gateMs * 1_000L
        if (parameters.targetLiveOffsetUs != C.TIME_UNSET) {
            gateUs = minOf(parameters.targetLiveOffsetUs / 2, gateUs)
        }
        if (gateUs <= 0L) return true
        val playoutUs = Util.getPlayoutDurationForMediaDuration(
            parameters.bufferedDurationUs,
            parameters.playbackSpeed
        )
        if (playoutUs >= gateUs) return true
        return base.getAllocator(parameters.playerId).totalBytesAllocated >= targetBufferBytes
    }

    override fun shouldContinuePreloading(
        playerId: PlayerId,
        timeline: Timeline,
        mediaPeriodId: MediaPeriodId,
        bufferedDurationUs: Long
    ): Boolean = base.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedDurationUs)

    private fun peakSelectedBitrateBps(trackSelections: Array<ExoTrackSelection?>): Long {
        var video = 0L
        var audio = 0L
        for (selection in trackSelections) {
            val group = selection?.trackGroup ?: continue
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> for (index in 0 until group.length) {
                    val bitrate = group.getFormat(index).bitrate
                    if (bitrate > video) video = bitrate.toLong()
                }
                C.TRACK_TYPE_AUDIO -> for (index in 0 until group.length) {
                    val bitrate = group.getFormat(index).bitrate
                    if (bitrate > audio) audio = bitrate.toLong()
                }
            }
        }
        return video + audio
    }
}

/** One-line budget summary for the build log, e.g. "24 MiB preset clamped to 16 MiB (heap 256 MiB)". */
internal fun describeByteBudget(budget: ByteBudget): String {
    val preset = mebibytes(budget.presetBytes)
    val effective = mebibytes(budget.effectiveBytes)
    val heap = mebibytes(budget.heapLimitBytes * budget.heapDivisor)
    return if (budget.clamped) "$preset MiB preset clamped to $effective MiB (heap $heap MiB)"
    else "$effective MiB preset (heap $heap MiB)"
}

private fun mebibytes(bytes: Long): String = String.format(Locale.US, "%.1f", bytes / 1_048_576f)

/** Compact form for dense rows, e.g. "15–50 s". */
internal fun describeWindow(window: BufferWindow): String =
    if (window.minBufferMs == window.maxBufferMs) {
        "window ${seconds(window.minBufferMs)} s"
    } else {
        "${seconds(window.minBufferMs)}–${seconds(window.maxBufferMs)} s"
    }

internal fun seconds(ms: Int): String =
    if (ms % 1000 == 0) (ms / 1000).toString()
    else String.format(Locale.US, "%.1f", ms / 1000f)
