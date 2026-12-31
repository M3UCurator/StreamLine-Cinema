package com.streamline.cinema.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Locale

internal data class OpenSubtitlesCandidate(
    val fileId: Int,
    val subtitle: AddonSubtitle
)

/**
 * Subtitle handler for direct TMDB-id providers. It accepts only valid Stremio
 * TMDB references (`tmdb:<id>` or `tmdb:<id>:<season>:<episode>`) and sends the
 * id directly to SubDL and OpenSubtitles REST API v1.
 */
object SubtitleHandler {
    fun parse(id: String?): TmdbSubtitleQuery? = TmdbSubtitleId.parse(id)

    suspend fun fetch(
        query: TmdbSubtitleQuery,
        settings: AppSettings,
        languages: List<String> = emptyList()
    ): List<AddonSubtitle> {
        if (query.tmdbId <= 0) return emptyList()
        val openSubtitlesKey = settings.openSubtitlesApiKey.trim()
        val subdlKey = settings.subdlApiKey.trim()
        if (openSubtitlesKey.isEmpty() && subdlKey.isEmpty()) return emptyList()
        val providerLanguages = languages.mapNotNull(SubtitleLanguages::twoLetter).distinct()
        return coroutineScope {
            buildList {
                if (subdlKey.isNotEmpty()) add(async(Dispatchers.IO) {
                    runCatching { searchSubdl(query, subdlKey, providerLanguages, languages) }
                        .getOrDefault(emptyList())
                })
                if (openSubtitlesKey.isNotEmpty()) add(async(Dispatchers.IO) {
                    runCatching { searchOpenSubtitles(query, openSubtitlesKey, providerLanguages, languages) }
                        .getOrDefault(emptyList())
                })
            }.awaitAll().flatten()
        }
    }

    private suspend fun searchSubdl(
        query: TmdbSubtitleQuery,
        apiKey: String,
        providerLanguages: List<String>,
        languages: List<String>
    ): List<AddonSubtitle> {
        val url = subdlSearchUrl(query, apiKey, providerLanguages) ?: return emptyList()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", Http.BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        val body = Http.client.await(request).use { response ->
            if (!response.isSuccessful) return emptyList()
            response.body?.string().orEmpty()
        }
        return parseSubdlResponse(body, query, languages)
    }

    private suspend fun searchOpenSubtitles(
        query: TmdbSubtitleQuery,
        apiKey: String,
        providerLanguages: List<String>,
        languages: List<String>
    ): List<AddonSubtitle> {
        val url = openSubtitlesSearchUrl(query, providerLanguages) ?: return emptyList()
        val request = Request.Builder()
            .url(url)
            .header("Api-Key", apiKey)
            .header("User-Agent", OPEN_SUBTITLES_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        val body = Http.client.await(request).use { response ->
            if (!response.isSuccessful) return emptyList()
            response.body?.string().orEmpty()
        }
        return coroutineScope {
            parseOpenSubtitlesSearch(body, query, languages)
                .take(MAX_OPENSUBTITLES_DOWNLOADS)
                .map { candidate ->
                    async(Dispatchers.IO) {
                        val linkBody = openSubtitlesDownload(candidate.fileId, apiKey) ?: return@async null
                        parseOpenSubtitlesDownload(candidate.subtitle, linkBody)
                    }
                }
                .awaitAll()
                .filterNotNull()
        }
    }

    private suspend fun openSubtitlesDownload(fileId: Int, apiKey: String): String? {
        val body = JSONObject().put("file_id", fileId).toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://api.opensubtitles.com/api/v1/download")
            .header("Api-Key", apiKey)
            .header("User-Agent", OPEN_SUBTITLES_USER_AGENT)
            .header("Accept", "application/json")
            .post(body)
            .build()
        val response = runCatching { Http.client.await(request) }.getOrNull() ?: return null
        return response.use { result ->
            if (!result.isSuccessful) return@use null
            result.body?.string()
        }
    }

    private const val MAX_OPENSUBTITLES_DOWNLOADS = 4
    internal const val OPEN_SUBTITLES_USER_AGENT = "StreamLineCinema v12.148"
}

/** SubDL `/subtitles` request URL for a parsed TMDB query. */
internal fun subdlSearchUrl(
    query: TmdbSubtitleQuery,
    apiKey: String,
    languages: List<String> = emptyList()
): String? = "https://api.subdl.com/api/v1/subtitles".toHttpUrlOrNull()
    ?.newBuilder()
    ?.addQueryParameter("api_key", apiKey)
    ?.addQueryParameter("tmdb_id", query.tmdbId.toString())
    ?.addQueryParameter("type", if (query.isSeries) "tv" else "movie")
    ?.addQueryParameter("unpack", "1")
    ?.addQueryParameter("subs_per_page", "30")
    ?.addQueryParameter("client", "custom_integration")
    ?.apply {
        if (query.isSeries) {
            addQueryParameter("season_number", query.season.toString())
            addQueryParameter("episode_number", query.episode.toString())
        }
        if (languages.isNotEmpty()) {
            addQueryParameter("languages", languages.joinToString(",") { it.uppercase(Locale.ROOT) })
        }
    }?.build()?.toString()

/** OpenSubtitles `/subtitles` request URL for a parsed TMDB query. */
internal fun openSubtitlesSearchUrl(
    query: TmdbSubtitleQuery,
    languages: List<String> = emptyList()
): String? = "https://api.opensubtitles.com/api/v1/subtitles".toHttpUrlOrNull()
    ?.newBuilder()
    ?.apply {
        if (query.isSeries) {
            addQueryParameter("parent_tmdb_id", query.tmdbId.toString())
            addQueryParameter("type", "episode")
            addQueryParameter("season_number", query.season.toString())
            addQueryParameter("episode_number", query.episode.toString())
        } else {
            addQueryParameter("tmdb_id", query.tmdbId.toString())
            addQueryParameter("type", "movie")
        }
        if (languages.isNotEmpty()) {
            addQueryParameter("languages", languages.sorted().joinToString(","))
        }
    }?.build()?.toString()

/** SubDL search response JSON → subtitle tracks. */
internal fun parseSubdlResponse(
    body: String,
    query: TmdbSubtitleQuery,
    languages: List<String> = emptyList()
): List<AddonSubtitle> {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
    if (!json.optBoolean("status", true)) return emptyList()
    val arr = json.optJSONArray("subtitles") ?: return emptyList()
    val allowed = SubtitleLanguages.codes(languages)
    val target = if (query.isSeries) SeriesEpisodeTarget(query.season!!, query.episode!!) else null
    val results = mutableListOf<AddonSubtitle>()
    for (index in 0 until arr.length()) {
        val item = arr.optJSONObject(index) ?: continue
        val unpacked = target?.let { pickSubdlUnpackFile(item, it) }
        val rawUrl: String
        val langRaw: String?
        val label: String?
        val zip: Boolean
        if (unpacked != null) {
            rawUrl = subdlUrl(unpacked.stringOrNull("url") ?: continue)
            langRaw = unpacked.stringOrNull("language")
                ?: item.stringOrNull("language") ?: item.stringOrNull("lang")
            label = unpacked.stringOrNull("release_name") ?: unpacked.stringOrNull("name")
            zip = false
        } else {
            rawUrl = subdlUrl(item.stringOrNull("url") ?: continue)
            langRaw = item.stringOrNull("language") ?: item.stringOrNull("lang")
            label = item.stringOrNull("release_name") ?: item.stringOrNull("name")
            zip = rawUrl.substringBefore('?').lowercase(Locale.ROOT).endsWith(".zip")
        }
        val lang = SubtitleLanguages.code(langRaw)
        if (allowed.isNotEmpty() && lang !in allowed) continue
        results += AddonSubtitle(
            url = SubtitleUris.encode(rawUrl, zip = zip),
            lang = lang,
            label = label,
            headers = SUBDL_HEADERS
        )
        if (results.size >= MAX_PROVIDER_RESULTS) break
    }
    return results
}

private fun subdlUrl(raw: String): String = when {
    raw.startsWith("http://", true) || raw.startsWith("https://", true) -> raw
    raw.startsWith("/") -> "https://dl.subdl.com$raw"
    else -> "https://dl.subdl.com/$raw"
}

private fun pickSubdlUnpackFile(item: JSONObject, target: SeriesEpisodeTarget): JSONObject? {
    val files = item.optJSONArray("unpack_files") ?: return null
    for (index in 0 until files.length()) {
        val file = files.optJSONObject(index) ?: continue
        val season = file.optInt("season", -1)
        val episode = file.optInt("episode", -1)
        if (season == target.season && episode == target.episode) return file
    }
    return null
}

/** OpenSubtitles `/subtitles` response JSON → downloadable candidates. */
internal fun parseOpenSubtitlesSearch(
    body: String,
    query: TmdbSubtitleQuery,
    languages: List<String> = emptyList()
): List<OpenSubtitlesCandidate> {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
    val arr = json.optJSONArray("data") ?: return emptyList()
    val allowed = SubtitleLanguages.codes(languages)
    return (0 until arr.length()).mapNotNull { index ->
        val item = arr.optJSONObject(index) ?: return@mapNotNull null
        val attrs = item.optJSONObject("attributes") ?: item
        val details = attrs.optJSONObject("feature_details")
        if (query.isSeries) {
            val season = details?.optInt("season_number", -1)
                ?.takeIf { it >= 0 } ?: details?.optInt("season", -1) ?: -1
            val episode = details?.optInt("episode_number", -1)
                ?.takeIf { it >= 0 } ?: details?.optInt("episode", -1) ?: -1
            if (season >= 0 && season != query.season) return@mapNotNull null
            if (episode >= 0 && episode != query.episode) return@mapNotNull null
        }
        // The download id is attributes.files[].file_id. data[].id is a
        // different record id and must not be sent to /download.
        val fileId = attrs.optJSONArray("files")
            ?.optJSONObject(0)
            ?.optInt("file_id", 0)
            ?.takeIf { it > 0 }
            ?: return@mapNotNull null
        val lang = SubtitleLanguages.code(
            attrs.stringOrNull("language") ?: attrs.stringOrNull("lang")
        )
        if (allowed.isNotEmpty() && lang !in allowed) return@mapNotNull null
        val label = attrs.stringOrNull("release")
            ?: details?.stringOrNull("title")
            ?: details?.stringOrNull("movie_name")
            ?: attrs.stringOrNull("movie_name")
        OpenSubtitlesCandidate(
            fileId = fileId,
            subtitle = AddonSubtitle(url = "", lang = lang, label = label)
        )
    }
}

/** Builds a playable subtitle track from the OpenSubtitles `/download` response. */
internal fun parseOpenSubtitlesDownload(base: AddonSubtitle, body: String): AddonSubtitle? {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
    val link = json.stringOrNull("link") ?: return null
    val fileName = json.stringOrNull("file_name").orEmpty()
    val zip = fileName.lowercase(Locale.ROOT).endsWith(".zip") ||
        link.substringBefore('?').lowercase(Locale.ROOT).endsWith(".zip")
    val headers = mapOf("User-Agent" to SubtitleHandler.OPEN_SUBTITLES_USER_AGENT)
    return base.copy(
        url = SubtitleUris.encode(link, zip = zip, headers = headers),
        headers = headers
    )
}

private val SUBDL_HEADERS = mapOf("Referer" to "https://subdl.com/")
private const val MAX_PROVIDER_RESULTS = 12

/** Quick check that an OpenSubtitles API key is accepted by the service. */
suspend fun testOpenSubtitlesKey(apiKey: String): Boolean {
    if (apiKey.isBlank()) return false
    val request = okhttp3.Request.Builder()
        .url("https://api.opensubtitles.com/api/v1/subtitles?tmdb_id=550")
        .header("Api-Key", apiKey.trim())
        .header("User-Agent", SubtitleHandler.OPEN_SUBTITLES_USER_AGENT)
        .header("Accept", "application/json")
        .build()
    return runCatching {
        Http.client.await(request).use { it.isSuccessful }
    }.getOrDefault(false)
}

/** Quick check that a SubDL API key is accepted by the service. */
suspend fun testSubdlKey(apiKey: String): Boolean {
    if (apiKey.isBlank()) return false
    val url = "https://api.subdl.com/api/v1/subtitles?api_key=${apiKey.trim()}&tmdb_id=550&type=movie"
    val request = okhttp3.Request.Builder()
        .url(url)
        .header("User-Agent", Http.BROWSER_USER_AGENT)
        .header("Accept", "application/json")
        .build()
    return runCatching {
        Http.client.await(request).use { it.isSuccessful }
    }.getOrDefault(false)
}
