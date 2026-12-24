@file:OptIn(UnstableApi::class)

package com.streamline.cinema.ui.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.hls.playlist.DefaultHlsPlaylistTracker
import androidx.media3.exoplayer.smoothstreaming.SsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.exoplayer.source.progressiveSubtitleSourceFactory
import androidx.media3.exoplayer.upstream.CmcdConfiguration
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleExtractor
import androidx.media3.extractor.text.SubtitleParser
import com.streamline.cinema.data.Http
import com.streamline.cinema.data.StreamKind
import com.streamline.cinema.data.StreamUrls
import java.io.IOException
import kotlin.random.Random

// Multiplier on the playlist's target duration before a non-advancing live
// playlist is declared stuck (Media3's own default is 3.5).
private const val PLAYLIST_STUCK_TARGET_DURATIONS = 10.0

/**
 * Picks the explicit Media3 source for each URL instead of relying on the
 * DefaultMediaSourceFactory heuristic: HLS and DASH get their own factories and
 * data source (bounded chunk read timeout), everything else stays progressive.
 *
 * Side-loaded subtitle configurations are merged here for adaptive sources the
 * same way [DefaultMediaSourceFactory] merges them for progressive media. The
 * bare adaptive factories ignore those configurations, so caption tracks would
 * otherwise be attached to the item but never fetched.
 */
internal class AdaptiveMediaSourceFactory(
    private val progressive: MediaSource.Factory,
    private val hls: MediaSource.Factory,
    private val dash: MediaSource.Factory,
    private val smoothStreaming: MediaSource.Factory,
    private val subtitleDataSource: DataSource.Factory,
    private var loadErrorPolicy: LoadErrorHandlingPolicy,
    private var subtitleParserFactory: SubtitleParser.Factory = DefaultSubtitleParserFactory()
) : MediaSource.Factory {

    private var parseSubtitlesDuringExtraction = true

    init {
        applySubtitleParserFactory()
        applyParseSubtitlesDuringExtraction()
    }

    override fun setDrmSessionManagerProvider(
        drmSessionManagerProvider: DrmSessionManagerProvider
    ): MediaSource.Factory {
        progressive.setDrmSessionManagerProvider(drmSessionManagerProvider)
        hls.setDrmSessionManagerProvider(drmSessionManagerProvider)
        dash.setDrmSessionManagerProvider(drmSessionManagerProvider)
        smoothStreaming.setDrmSessionManagerProvider(drmSessionManagerProvider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(
        loadErrorHandlingPolicy: LoadErrorHandlingPolicy
    ): MediaSource.Factory {
        loadErrorPolicy = loadErrorHandlingPolicy
        progressive.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        hls.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        dash.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        smoothStreaming.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        return this
    }

    override fun setCmcdConfigurationFactory(
        cmcdConfigurationFactory: CmcdConfiguration.Factory
    ): MediaSource.Factory {
        // CMCD applies to every adaptive factory we build.
        progressive.setCmcdConfigurationFactory(cmcdConfigurationFactory)
        hls.setCmcdConfigurationFactory(cmcdConfigurationFactory)
        dash.setCmcdConfigurationFactory(cmcdConfigurationFactory)
        smoothStreaming.setCmcdConfigurationFactory(cmcdConfigurationFactory)
        return this
    }

    override fun setSubtitleParserFactory(
        subtitleParserFactory: SubtitleParser.Factory
    ): MediaSource.Factory {
        this.subtitleParserFactory = subtitleParserFactory
        applySubtitleParserFactory()
        return this
    }

    private fun applySubtitleParserFactory() {
        progressive.setSubtitleParserFactory(subtitleParserFactory)
        hls.setSubtitleParserFactory(subtitleParserFactory)
        dash.setSubtitleParserFactory(subtitleParserFactory)
        smoothStreaming.setSubtitleParserFactory(subtitleParserFactory)
    }

    @Suppress("DEPRECATION")
    override fun experimentalParseSubtitlesDuringExtraction(
        parseSubtitlesDuringExtraction: Boolean
    ): MediaSource.Factory {
        this.parseSubtitlesDuringExtraction = parseSubtitlesDuringExtraction
        applyParseSubtitlesDuringExtraction()
        return this
    }

    // The bare HLS/DASH/SmoothStreaming factories default this to false, which
    // would leave embedded text tracks (including CEA-608/708) on the legacy
    // renderer path and bypass the parser factory above.
    @Suppress("DEPRECATION")
    private fun applyParseSubtitlesDuringExtraction() {
        progressive.experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction)
        hls.experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction)
        dash.experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction)
        smoothStreaming.experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction)
    }

    override fun getSupportedTypes(): IntArray = progressive.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val mimeType = mediaItem.localConfiguration?.mimeType
        val path = mediaItem.localConfiguration?.uri?.lastPathSegment?.lowercase()
        return when {
            mimeType == MimeTypes.APPLICATION_M3U8 || path?.endsWith(".m3u8") == true ->
                mergeSubtitles(hls.createMediaSource(mediaItem), mediaItem)
            mimeType == MimeTypes.APPLICATION_MPD || path?.endsWith(".mpd") == true ->
                mergeSubtitles(dash.createMediaSource(mediaItem), mediaItem)
            mimeType == MimeTypes.APPLICATION_SS || isSmoothStreamingPath(path) ->
                mergeSubtitles(smoothStreaming.createMediaSource(mediaItem), mediaItem)
            // DefaultMediaSourceFactory already merges side-loaded subtitles for
            // progressive media using the parser factory propagated above.
            else -> progressive.createMediaSource(mediaItem)
        }
    }

    @Suppress("DEPRECATION")
    private fun mergeSubtitles(source: MediaSource, mediaItem: MediaItem): MediaSource {
        val configs = mediaItem.localConfiguration?.subtitleConfigurations.orEmpty()
        if (configs.isEmpty()) return source
        val sources = ArrayList<MediaSource>(configs.size + 1)
        sources.add(source)
        if (parseSubtitlesDuringExtraction) {
            configs.forEach { config ->
                sources.add(progressiveSubtitleSource(config))
            }
        } else {
            val factory = SingleSampleMediaSource.Factory(subtitleDataSource)
                .setLoadErrorHandlingPolicy(loadErrorPolicy)
            configs.forEach { config ->
                sources.add(factory.createMediaSource(config, C.TIME_UNSET))
            }
        }
        // Keep Media3's exact merge behavior: no period-offset or duration
        // adjustment. As in Media3, side-loaded subtitles are not supported for
        // multi-period DASH.
        return MergingMediaSource(*sources.toTypedArray())
    }

    private fun progressiveSubtitleSource(
        config: MediaItem.SubtitleConfiguration
    ): MediaSource {
        val format = Format.Builder()
            .setSampleMimeType(config.mimeType)
            .setLanguage(config.language)
            .setSelectionFlags(config.selectionFlags)
            .setRoleFlags(config.roleFlags)
            .setLabel(config.label)
            .setId(config.id)
            .build()
        val supported = subtitleParserFactory.supportsFormat(format)
        val extractorsFactory = ExtractorsFactory {
            arrayOf<Extractor>(
                if (supported) {
                    SubtitleExtractor(subtitleParserFactory.create(format), /* format= */ null)
                } else {
                    UnknownSubtitlesExtractor(format)
                }
            )
        }
        val trackFormat = if (supported) {
            format.buildUpon()
                .setSampleMimeType(MimeTypes.APPLICATION_MEDIA3_CUES)
                .setCodecs(format.sampleMimeType)
                .setCueReplacementBehavior(subtitleParserFactory.getCueReplacementBehavior(format))
                .build()
        } else {
            format
        }
        return progressiveSubtitleSourceFactory(
            dataSourceFactory = subtitleDataSource,
            extractorsFactory = extractorsFactory,
            loadErrorHandlingPolicy = loadErrorPolicy,
            trackId = SubtitleExtractor.TRACK_ID,
            trackFormat = trackFormat
        ).createMediaSource(MediaItem.fromUri(config.uri.toString()))
    }
}

/**
 * Media3's fallback extractor for subtitle MIME types the parser factory does
 * not support: expose the track as unknown text and skip its bytes.
 */
private class UnknownSubtitlesExtractor(private val format: Format) : Extractor {

    override fun sniff(input: ExtractorInput): Boolean = true

    override fun init(output: ExtractorOutput) {
        val trackOutput: TrackOutput = output.track(SubtitleExtractor.TRACK_ID, C.TRACK_TYPE_TEXT)
        output.seekMap(SeekMap.Unseekable(C.TIME_UNSET))
        output.endTracks()
        trackOutput.format(
            format.buildUpon()
                .setSampleMimeType(MimeTypes.TEXT_UNKNOWN)
                .setCodecs(format.sampleMimeType)
                .build()
        )
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        val skipResult = input.skip(Int.MAX_VALUE)
        if (skipResult == Extractor.RESULT_END_OF_INPUT) {
            return Extractor.RESULT_END_OF_INPUT
        }
        return Extractor.RESULT_CONTINUE
    }

    override fun seek(position: Long, timeUs: Long) = Unit

    override fun release() = Unit
}

/**
 * Retries transport failures (timeouts, resets, truncated chunks) with an
 * exponential backoff, but fails fast on outcomes a retry cannot cure: a
 * definitive HTTP 4xx, or a manifest/container the demuxer does not support.
 * Malformed bytes usually mean a truncated transfer, so they keep one retry
 * before the source is declared dead; after that the panel/failover path owns
 * it instead of grinding through the whole transport budget.
 */
internal class StreamLoadErrorPolicy(private val minRetries: Int) :
    DefaultLoadErrorHandlingPolicy(minRetries) {

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val error = loadErrorInfo.exception
        val http = error as? HttpDataSource.InvalidResponseCodeException
        val status = http?.responseCode
        val retryAfter = http?.let { retryAfterMs(it.headerFields, System.currentTimeMillis()) }
        // Jitter spreads retries from concurrent segment/manifest loads so a
        // 429 or a brief edge reset does not turn into a synchronised burst.
        val jitter = 0.8 + Random.nextDouble() * 0.4
        return streamRetryDelayMs(
            httpStatusCode = status,
            parserError = error as? ParserException,
            errorCount = loadErrorInfo.errorCount,
            retryAfterMs = retryAfter,
            jitter = jitter
        )
    }

    // Media segments take the resolved budget; manifests, keys and
    // initialization sections get two more because each is a single small
    // request and the player cannot start at all without them.
    override fun getMinimumLoadableRetryCount(dataType: Int): Int =
        if (dataType == C.DATA_TYPE_MEDIA) minRetries else minRetries + 2
}

/**
 * The retry decision behind [StreamLoadErrorPolicy], kept pure so it can be
 * unit tested: `C.TIME_UNSET` means the load is final, otherwise the delay
 * before the next attempt.
 */
internal fun streamRetryDelayMs(
    httpStatusCode: Int?,
    parserError: ParserException?,
    errorCount: Int,
    retryAfterMs: Long? = null,
    jitter: Double = 1.0
): Long {
    // A throttled provider wants fewer requests, not faster ones. Honour its
    // Retry-After hint when present, otherwise back off exponentially with
    // jitter; cap the loader wait so a long ban still reaches the player-level
    // provider backoff and the OSD countdown.
    if (httpStatusCode == 429) {
        val base = retryAfterMs
            ?: (1_000L shl (errorCount - 1).coerceIn(0, 5)).coerceAtMost(30_000L)
        val wait = base.coerceIn(1_000L, 30_000L)
        return jitteredMs(wait, jitter)
    }
    if (httpStatusCode != null &&
        httpStatusCode in 400..499 &&
        httpStatusCode != 408
    ) {
        return C.TIME_UNSET
    }
    if (parserError != null) {
        // Legal syntax this demuxer does not implement (including an
        // unrecognised container) cannot become readable on a retry.
        if (!parserError.contentIsMalformed) return C.TIME_UNSET
        // Malformed bytes are usually a truncated transfer: one retry is
        // worth it, after that the source itself is broken.
        if (errorCount > 1) return C.TIME_UNSET
    }
    val exponent = (errorCount - 1).coerceIn(0, 4)
    return (500L shl exponent).coerceAtMost(8_000L)
}

private fun jitteredMs(baseMs: Long, jitter: Double): Long =
    (baseMs * jitter.coerceIn(0.5, 1.5)).toLong().coerceAtLeast(250L)

internal fun adaptiveSourceFactories(
    progressiveDataSource: androidx.media3.datasource.DataSource.Factory,
    adaptiveDataSource: androidx.media3.datasource.DataSource.Factory,
    policy: LoadErrorHandlingPolicy,
    subtitleParserFactory: SubtitleParser.Factory = DefaultSubtitleParserFactory(),
    subtitleUserAgent: String = Http.BROWSER_USER_AGENT,
    subtitleHeaders: Map<String, String> = emptyMap()
): MediaSource.Factory {
    val progressive = DefaultMediaSourceFactory(
        SubtitleExtractionDataSourceFactory(
            progressiveDataSource,
            subtitleUserAgent,
            subtitleHeaders
        )
    ).setLoadErrorHandlingPolicy(policy)
    val hls = HlsMediaSource.Factory(adaptiveDataSource)
        .setLoadErrorHandlingPolicy(policy)
        // Chunkless preparation drives ABR from the master playlist immediately
        // instead of waiting for the first segment to reveal the renditions.
        .setAllowChunklessPreparation(true)
        // Media3 calls a non-advancing playlist stuck after 3.5 target
        // durations, which is 7 s on a 2 s-segment live channel: a couple of
        // slow refreshes then end a healthy stream as ERROR_CODE_TIMEOUT. Ten
        // durations give a short-window CDN room to catch up, while the 15 s
        // stall watchdog still catches a playhead that really stopped.
        .setPlaylistTrackerFactory { dataSource, errorPolicy, parser, cmcd, executor ->
            DefaultHlsPlaylistTracker(
                dataSource,
                errorPolicy,
                parser,
                cmcd,
                PLAYLIST_STUCK_TARGET_DURATIONS,
                executor
            )
        }
    val dash = DashMediaSource.Factory(adaptiveDataSource)
        .setLoadErrorHandlingPolicy(policy)
    val smoothStreaming = SsMediaSource.Factory(adaptiveDataSource)
        .setLoadErrorHandlingPolicy(policy)
    return AdaptiveMediaSourceFactory(
        progressive = progressive,
        hls = hls,
        dash = dash,
        smoothStreaming = smoothStreaming,
        subtitleDataSource = SubtitleExtractionDataSourceFactory(
            adaptiveDataSource,
            subtitleUserAgent,
            subtitleHeaders
        ),
        loadErrorPolicy = policy,
        subtitleParserFactory = subtitleParserFactory
    )
}

private fun isSmoothStreamingPath(path: String?): Boolean =
    path == "manifest" || path?.endsWith(".ism") == true || path?.endsWith(".ismc") == true

internal fun adaptiveMimeType(url: String?, kind: StreamKind? = null): String? {
    when (kind) {
        StreamKind.HLS -> return MimeTypes.APPLICATION_M3U8
        StreamKind.DASH -> return MimeTypes.APPLICATION_MPD
        StreamKind.SMOOTH -> return MimeTypes.APPLICATION_SS
        null -> Unit
    }
    return StreamUrls.kindOf(url)?.media3Mime()
}

/** Exact Media3 constant; DefaultMediaSourceFactory compares case-sensitively. */
internal fun StreamKind.media3Mime(): String = when (this) {
    StreamKind.HLS -> MimeTypes.APPLICATION_M3U8
    StreamKind.DASH -> MimeTypes.APPLICATION_MPD
    StreamKind.SMOOTH -> MimeTypes.APPLICATION_SS
}
