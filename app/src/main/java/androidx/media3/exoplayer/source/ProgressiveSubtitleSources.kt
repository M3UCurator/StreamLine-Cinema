package androidx.media3.exoplayer.source

import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

/**
 * Bridge to Media3's package-private single-track lazy loading hook.
 *
 * `DefaultMediaSourceFactory` uses this exact factory setup for side-loaded
 * subtitles parsed during extraction. Keeping the helper in Media3's source
 * package lets this app mirror that behavior instead of eagerly loading
 * subtitle files that are not selected.
 */
@OptIn(UnstableApi::class)
internal fun progressiveSubtitleSourceFactory(
    dataSourceFactory: DataSource.Factory,
    extractorsFactory: ExtractorsFactory,
    loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
    trackId: Int,
    trackFormat: Format
): ProgressiveMediaSource.Factory =
    ProgressiveMediaSource.Factory(dataSourceFactory, extractorsFactory)
        .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        .enableLazyLoadingWithSingleTrack(trackId, trackFormat)
