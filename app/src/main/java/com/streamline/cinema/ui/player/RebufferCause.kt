package com.streamline.cinema.ui.player

import android.util.Log
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import java.io.IOException

/**
 * Why playback fell into buffering after it had already been playing. Media3
 * reports the rebuffer count but not what caused it; the tracker looks at the
 * events an AnalyticsListener sees just before the stall.
 */
internal enum class RebufferCause(val label: String) {
    /** A segment or manifest load failed and the retry policy had to recover. */
    LOAD_ERROR("network/load error"),
    /** ABR switched rendition (or the player forced the highest one) just before. */
    VARIANT_SWITCH("ABR variant switch"),
    /** The measured estimate is below the selected rendition bitrate. */
    LOW_BANDWIDTH("throughput below bitrate"),
    /** The decoder dropped frames just before the stall. */
    DECODER("decoder/dropped frames"),
    /** No recent event explains it: the buffer ran empty. */
    BUFFER_EMPTY("buffer empty")
}

internal data class RebufferReport(
    val cause: RebufferCause,
    val detail: String
)

/**
 * Classifies one rebuffer from the events an AnalyticsListener reports. Pure
 * logic, so a unit test can feed fixed timestamps and bitrates without a
 * running player.
 */
internal class RebufferCauseTracker(
    private val eventWindowMs: Long = 5_000L,
    private val loadErrorWindowMs: Long = 10_000L
) {
    private var lastLoadErrorAtMs = Long.MIN_VALUE
    private var lastLoadErrorName: String? = null
    private var lastVariantSwitchAtMs = Long.MIN_VALUE
    private var lastDroppedFramesAtMs = Long.MIN_VALUE
    private var bandwidthEstimateBps = 0L
    private var selectedVideoBitrateBps = 0L

    fun onLoadError(nowMs: Long, errorName: String?) {
        lastLoadErrorAtMs = nowMs
        lastLoadErrorName = errorName
    }

    fun onVariantSwitch(nowMs: Long, bitrateBps: Int) {
        lastVariantSwitchAtMs = nowMs
        if (bitrateBps > 0) selectedVideoBitrateBps = bitrateBps.toLong()
    }

    fun onDroppedFrames(nowMs: Long, droppedFrames: Int) {
        if (droppedFrames > 0) lastDroppedFramesAtMs = nowMs
    }

    fun onBandwidthEstimate(nowMs: Long, estimateBps: Long) {
        if (estimateBps > 0L) bandwidthEstimateBps = estimateBps
    }

    fun onRebufferStart(nowMs: Long): RebufferReport {
        val loadError = recent(nowMs, lastLoadErrorAtMs, loadErrorWindowMs)
        val variantSwitch = recent(nowMs, lastVariantSwitchAtMs, eventWindowMs)
        val droppedFrames = recent(nowMs, lastDroppedFramesAtMs, eventWindowMs)
        val lowBandwidth = bandwidthEstimateBps > 0L &&
            selectedVideoBitrateBps > 0L &&
            bandwidthEstimateBps < selectedVideoBitrateBps
        val cause = when {
            loadError -> RebufferCause.LOAD_ERROR
            variantSwitch -> RebufferCause.VARIANT_SWITCH
            lowBandwidth -> RebufferCause.LOW_BANDWIDTH
            droppedFrames -> RebufferCause.DECODER
            else -> RebufferCause.BUFFER_EMPTY
        }
        val detail = buildList {
            if (loadError) add("load error ${lastLoadErrorName ?: "IOException"}")
            if (variantSwitch) add("switch ${selectedVideoBitrateBps / 1_000} kbps")
            if (bandwidthEstimateBps > 0L) add("estimate ${bandwidthEstimateBps / 1_000} kbps")
            if (selectedVideoBitrateBps > 0L) add("rendition ${selectedVideoBitrateBps / 1_000} kbps")
            if (droppedFrames) add("dropped frames")
        }.joinToString(" · ").ifEmpty { "no recent load or variant event" }
        // One rebuffer consumes the recent events, so the next one must be
        // explained by events that happen after this one.
        lastLoadErrorAtMs = Long.MIN_VALUE
        lastLoadErrorName = null
        lastVariantSwitchAtMs = Long.MIN_VALUE
        lastDroppedFramesAtMs = Long.MIN_VALUE
        bandwidthEstimateBps = 0L
        selectedVideoBitrateBps = 0L
        return RebufferReport(cause, detail)
    }

    private fun recent(nowMs: Long, atMs: Long, windowMs: Long): Boolean =
        atMs != Long.MIN_VALUE && nowMs >= atMs && nowMs - atMs <= windowMs
}

/** Records and logs the cause of each live or VOD rebuffer from Media3 events. */
@OptIn(UnstableApi::class)
internal class RebufferCauseProbe : AnalyticsListener {
    private val tracker = RebufferCauseTracker()
    private var reachedReady = false

    @Volatile var lastCause: RebufferCause? = null
        private set
    @Volatile var rebufferCount: Int = 0
        private set

    internal fun onPlaybackState(realtimeMs: Long, playbackState: Int) {
        when (playbackState) {
            Player.STATE_READY -> reachedReady = true
            Player.STATE_BUFFERING -> if (reachedReady) {
                val report = tracker.onRebufferStart(realtimeMs)
                lastCause = report.cause
                rebufferCount++
                Log.i(TAG, "Rebuffer · ${report.cause.label} · ${report.detail}")
            }
        }
    }

    /** Format changes before READY are the first rendition, not an ABR switch. */
    internal fun onFormatChanged(realtimeMs: Long, bitrateBps: Int) {
        if (reachedReady) tracker.onVariantSwitch(realtimeMs, bitrateBps)
    }

    internal fun onLoadFailed(realtimeMs: Long, errorName: String?) {
        tracker.onLoadError(realtimeMs, errorName)
    }

    internal fun onFramesDropped(realtimeMs: Long, droppedFrames: Int) {
        tracker.onDroppedFrames(realtimeMs, droppedFrames)
    }

    internal fun onBandwidth(realtimeMs: Long, estimateBps: Long) {
        tracker.onBandwidthEstimate(realtimeMs, estimateBps)
    }

    override fun onPlaybackStateChanged(
        eventTime: AnalyticsListener.EventTime,
        playbackState: Int
    ) = onPlaybackState(eventTime.realtimeMs, playbackState)

    override fun onLoadError(
        eventTime: AnalyticsListener.EventTime,
        loadEventInfo: LoadEventInfo,
        mediaLoadData: MediaLoadData,
        exception: IOException,
        canceled: Boolean
    ) {
        if (!canceled) onLoadFailed(eventTime.realtimeMs, exception.javaClass.simpleName)
    }

    override fun onVideoInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?
    ) = onFormatChanged(eventTime.realtimeMs, format.bitrate)

    override fun onDroppedVideoFrames(
        eventTime: AnalyticsListener.EventTime,
        droppedFrames: Int,
        elapsedMs: Long
    ) = onFramesDropped(eventTime.realtimeMs, droppedFrames)

    override fun onBandwidthEstimate(
        eventTime: AnalyticsListener.EventTime,
        totalLoadTimeMs: Int,
        totalBytesLoaded: Long,
        bitrateEstimate: Long
    ) = onBandwidth(eventTime.realtimeMs, bitrateEstimate)

    private companion object {
        const val TAG = "StreamLine:player"
    }
}
