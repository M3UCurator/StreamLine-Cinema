@file:OptIn(UnstableApi::class)

package com.streamline.cinema.ui.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.streamline.cinema.data.BrowserMask
import com.streamline.cinema.data.Http
import com.streamline.cinema.data.SeriesEpisodeTarget
import com.streamline.cinema.data.StreamUrls
import com.streamline.cinema.data.SubtitleUriRegistry
import com.streamline.cinema.data.SubtitleUris
import okhttp3.Headers
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale
import java.util.zip.ZipInputStream

/** Picks the subtitle file that belongs to the requested episode inside a ZIP. */
internal object EpisodeMatcher {
    private val SXXEXX = Regex("""(?:^|[^a-z0-9])s(\d{1,2})[ ._-]*e(\d{1,3})(?:[^0-9]|$)""", RegexOption.IGNORE_CASE)
    private val NXNN = Regex("""(?:^|[^a-z0-9])(\d{1,2})x(\d{1,3})(?:[^0-9]|$)""", RegexOption.IGNORE_CASE)
    private val SEASON_FOLDER = Regex("""(?:^|[/\\])season[ ._-]*(\d{1,2})\b""", RegexOption.IGNORE_CASE)
    private val COMPACT = Regex("""(?:^|[ ._\-/\\])(\d)(\d{2})(?:[ ._\-/\\]|$)""")
    private val SAMPLE = Regex("""(?:^|[^a-z])(sample|promo|trailer|preview|teaser)(?:[^a-z]|$)""", RegexOption.IGNORE_CASE)
    private val SUBTITLE_EXT = setOf("srt", "vtt", "ass", "ssa", "sub")

    fun isSample(name: String): Boolean = SAMPLE.containsMatchIn(name)

    private fun extension(name: String): String =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    fun isSubtitleFile(name: String): Boolean = extension(name) in SUBTITLE_EXT

    /** Returns null when the filename has no episode marker we understand. */
    fun parseMarker(name: String): Pair<Int, Int>? {
        SXXEXX.find(name)?.let { match ->
            val season = match.groupValues[1].toIntOrNull() ?: return@let
            val episode = match.groupValues[2].toIntOrNull() ?: return@let
            return season to episode
        }
        NXNN.find(name)?.let { match ->
            val season = match.groupValues[1].toIntOrNull() ?: return@let
            val episode = match.groupValues[2].toIntOrNull() ?: return@let
            if ((season to episode) in ASPECT_PAIRS) return@let
            return season to episode
        }
        COMPACT.find(name)?.let { match ->
            val season = match.groupValues[1].toIntOrNull() ?: return@let
            val episode = match.groupValues[2].toIntOrNull() ?: return@let
            if (season !in 1..30 || episode == 0) return@let
            return season to episode
        }
        return null
    }

    fun score(name: String, target: SeriesEpisodeTarget?): Int {
        var score = 0
        if (extension(name) == "srt") score += 20
        if (isSample(name)) score -= 10_000
        val marker = parseMarker(name)
        val folderSeason = SEASON_FOLDER.find(name)?.groupValues?.get(1)?.toIntOrNull()
        if (target == null) return score
        when {
            marker != null && marker == target.season to target.episode -> score += 1_000
            marker != null && marker.second == target.episode &&
                (marker.first == target.season || folderSeason == target.season) -> score += 700
            marker != null -> score -= 600
            folderSeason != null && folderSeason == target.season -> score += 100
            folderSeason != null -> score -= 150
        }
        return score
    }

    fun pick(
        entries: List<Pair<String, ByteArray>>,
        target: SeriesEpisodeTarget?
    ): Pair<String, ByteArray>? {
        if (entries.isEmpty()) return null
        val srt = entries.filter { extension(it.first) == "srt" }
        val pool = srt.ifEmpty { entries.filter { isSubtitleFile(it.first) } }.ifEmpty { entries }
        if (target != null) {
            val matching = pool.filter { parseMarker(it.first) != null }
            val best = matching.maxByOrNull { score(it.first, target) }
            if (best != null && !isSample(best.first) && score(best.first, target) > 0) return best
        }
        val nonSample = pool.filterNot { isSample(it.first) }.ifEmpty { pool }
        return nonSample.maxByOrNull { it.second.size }
    }

    private val ASPECT_PAIRS = setOf(16 to 9, 16 to 10, 21 to 9, 4 to 3)
}

/**
 * Data source for `subzip://` and `subraw://` subtitle URIs. It decodes the real
 * URL from the URI, reads optional headers from [SubtitleUriRegistry], downloads
 * the file, and picks the episode-matched subtitle from a ZIP when needed.
 * Other URIs pass through to [fallback].
 */
internal class SubtitleExtractionDataSource(
    private val fallback: DataSource.Factory? = null,
    private val userAgent: String = Http.BROWSER_USER_AGENT,
    private val defaultHeaders: Map<String, String> = emptyMap()
) : BaseDataSource(/* isNetwork = */ true) {

    private var delegate: DataSource? = null
    private var bytes: ByteArray = ByteArray(0)
    private var position = 0
    private var openedUri: Uri? = null

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != SubtitleUris.ZIP_SCHEME && scheme != SubtitleUris.RAW_SCHEME) {
            val factory = fallback ?: throw IOException("No fallback data source for $uri")
            val next = factory.createDataSource()
            delegate = next
            return next.open(dataSpec)
        }
        openedUri = uri
        transferInitializing(dataSpec)
        val raw = uri.toString()
        val target = SubtitleUris.targetUrl(uri) ?: throw IOException("Invalid subtitle URI")
        val profileHeaders = BrowserMask.withDefaults(
            StreamUrls.mergeHeaders(
                mapOf("User-Agent" to userAgent.ifBlank { Http.BROWSER_USER_AGENT }),
                defaultHeaders
            )
        )
        val mergedHeaders = StreamUrls.mergeHeaders(
            profileHeaders,
            SubtitleUriRegistry.headersFor(raw)
        )
        val headers = Headers.Builder().apply {
            mergedHeaders.forEach { (name, value) ->
                runCatching { add(name, value) }
            }
            if (get("Accept") == null) set("Accept", "*/*")
        }.build()
        val request = Request.Builder().url(target).headers(headers).build()
        val downloaded = Http.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Subtitle HTTP ${response.code}")
            val body = response.body ?: throw IOException("Empty subtitle response")
            readLimited(body.byteStream(), MAX_SUBTITLE_BYTES)
        }
        bytes = decodeSubtitlePayload(raw, downloaded, SubtitleUriRegistry.targetFor(raw))
        position = 0
        return bytes.size.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        delegate?.let { return it.read(buffer, offset, length) }
        if (position >= bytes.size) return C.RESULT_END_OF_INPUT
        if (length == 0) return 0
        val count = minOf(length, bytes.size - position)
        System.arraycopy(bytes, position, buffer, offset, count)
        position += count
        bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = delegate?.uri ?: openedUri

    override fun getResponseHeaders(): Map<String, List<String>> =
        delegate?.responseHeaders ?: emptyMap()

    override fun close() {
        delegate?.close()
        delegate = null
        openedUri = null
        bytes = ByteArray(0)
        position = 0
        transferEnded()
    }

    /** Decodes the downloaded bytes for a subtitle URI and selects a ZIP member when needed. */
    internal fun decodeSubtitlePayload(
        uri: String,
        downloaded: ByteArray,
        target: SeriesEpisodeTarget?
    ): ByteArray {
        val scheme = uri.substringBefore("://", "").lowercase(Locale.ROOT)
        return when {
            scheme == SubtitleUris.ZIP_SCHEME -> extractFromZip(downloaded, target)
            scheme == SubtitleUris.RAW_SCHEME && looksLikeZip(downloaded) -> extractFromZip(downloaded, target)
            else -> downloaded
        }
    }

    private fun extractFromZip(data: ByteArray, target: SeriesEpisodeTarget?): ByteArray {
        if (!looksLikeZip(data)) throw IOException("Invalid subtitle ZIP")
        val entries = mutableListOf<Pair<String, ByteArray>>()
        var totalRead = 0
        ZipInputStream(ByteArrayInputStream(data)).use { zip ->
            while (entries.size < MAX_ZIP_ENTRIES) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val name = entry.name
                if (!EpisodeMatcher.isSubtitleFile(name)) continue
                val out = ByteArrayOutputStream()
                val chunk = ByteArray(8 * 1024)
                var entrySize = 0
                var tooLarge = false
                while (true) {
                    val read = zip.read(chunk)
                    if (read < 0) break
                    entrySize += read
                    totalRead += read
                    if (entrySize > MAX_SUBTITLE_ENTRY_BYTES || totalRead > MAX_ZIP_BYTES) {
                        tooLarge = true
                        break
                    }
                    out.write(chunk, 0, read)
                }
                if (tooLarge) {
                    if (totalRead > MAX_ZIP_BYTES) break
                    continue
                }
                entries += name to out.toByteArray()
            }
        }
        return EpisodeMatcher.pick(entries, target)?.second
            ?: throw IOException("No subtitle file found in ZIP")
    }

    private fun looksLikeZip(data: ByteArray): Boolean =
        data.size >= 4 && data[0] == 'P'.code.toByte() && data[1] == 'K'.code.toByte() &&
            (data[2] == 3.toByte() || data[2] == 5.toByte() || data[2] == 7.toByte())

    private fun readLimited(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        stream.use {
            while (true) {
                val read = it.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) throw IOException("Subtitle file is too large")
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    private companion object {
        const val MAX_SUBTITLE_BYTES = 16 * 1024 * 1024
        const val MAX_SUBTITLE_ENTRY_BYTES = 8 * 1024 * 1024
        const val MAX_ZIP_BYTES = 32 * 1024 * 1024
        const val MAX_ZIP_ENTRIES = 200
    }
}

/** Passes `subzip://` and `subraw://` to [SubtitleExtractionDataSource]; other URIs use [fallback]. */
internal class SubtitleExtractionDataSourceFactory(
    private val fallback: DataSource.Factory,
    private val userAgent: String = Http.BROWSER_USER_AGENT,
    private val defaultHeaders: Map<String, String> = emptyMap()
) : DataSource.Factory {
    override fun createDataSource(): DataSource =
        SubtitleExtractionDataSource(fallback, userAgent, defaultHeaders)
}

