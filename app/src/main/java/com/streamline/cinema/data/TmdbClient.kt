package com.streamline.cinema.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class TmdbException(message: String) : IOException(message)

private val TITLE_YEAR = Regex("""\(\s*(?:19|20)\d{2}\s*\)""")
private val TITLE_PUNCTUATION = Regex("""[^\p{L}\p{N}]+""")
private val TITLE_SPACES = Regex("""\s+""")

/** Query text for a title-only lookup, without a parenthesized year. */
internal fun tmdbTitleQuery(title: String): String =
    TITLE_SPACES.replace(TITLE_YEAR.replace(title, " ").trim(), " ")

/** Comparison key: case, punctuation and a bracketed year do not count. */
internal fun tmdbTitleKey(title: String): String =
    TITLE_PUNCTUATION.replace(tmdbTitleQuery(title).lowercase(Locale.ROOT), " ").trim()

/**
 * Picks the TMDB candidate that matches an addon card by exact title and year.
 * With a known year the candidate must be within one year; a wrong title or a
 * different year returns null, so a card never borrows another title's id.
 */
internal fun bestTmdbTitleMatch(
    title: String,
    year: String?,
    type: MediaType,
    candidates: List<CatalogItem>
): CatalogItem? {
    val key = tmdbTitleKey(title)
    if (key.isEmpty()) return null
    val matches = candidates.filter { it.type == type && tmdbTitleKey(it.title) == key }
    if (matches.isEmpty()) return null
    val wantedYear = year?.take(4)?.toIntOrNull() ?: return matches.first()
    return matches
        .mapNotNull { candidate ->
            val candidateYear = candidate.yearLabel.toIntOrNull() ?: return@mapNotNull null
            val gap = kotlin.math.abs(candidateYear - wantedYear)
            if (gap <= 1) gap to candidate else null
        }
        .minByOrNull { it.first }
        ?.second
}

/**
 * Session-scoped record of titles whose TMDB detail endpoint answered 404/410.
 * The list filter is local and makes no requests: a gone title is marked when
 * someone opens it, then disappears from later search and discovery results.
 */
internal class UnavailableTitles(private val limit: Int = 5_000) {
    private val keys = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    private fun key(type: MediaType, tmdbId: Int): String = "${type.name}:$tmdbId"

    fun isUnavailable(type: MediaType, tmdbId: Int): Boolean =
        keys.containsKey(key(type, tmdbId))

    fun mark(type: MediaType, tmdbId: Int) {
        if (keys.size >= limit) keys.clear()
        keys[key(type, tmdbId)] = true
    }

    fun clear(type: MediaType, tmdbId: Int) {
        keys.remove(key(type, tmdbId))
    }

    fun filter(items: List<CatalogItem>): List<CatalogItem> =
        items.filterNot { isUnavailable(it.type, it.tmdbId) }

    companion object {
        /** True only for the TMDB errors that mean the title does not exist. */
        fun isGoneError(t: Throwable): Boolean {
            val message = t.message.orEmpty()
            return message.contains("TMDB HTTP 404") || message.contains("TMDB HTTP 410")
        }
    }
}

class TmdbClient(private val settingsStore: SettingsStore) {

    private val settings get() = settingsStore.settings.value

    private companion object {
        // Search fans out over the first ten pages; TMDB serves 20 titles per page.
        const val SEARCH_PAGES = 10
        const val TMDB_PAGE_SIZE = 20
        /** TMDB discover stops answering past page 500. */
        const val MAX_DISCOVER_PAGE = 500
    }

    /** Titles whose detail endpoint answered 404/410 this session. */
    private val unavailable = UnavailableTitles()

    /** Provider logos fetched once per session; null until the first load. */
    private var providerLogoCache: Map<Int, String>? = null

    suspend fun search(query: String, filter: MediaType?, adult: Boolean): List<CatalogItem> {
        val path = when (filter) {
            MediaType.MOVIE -> "search/movie"
            MediaType.TV -> "search/tv"
            null -> "search/multi"
        }
        fun params(page: Int) = mapOf(
            "query" to query,
            "include_adult" to adult.toString(),
            "page" to page.toString()
        )
        val first = requestJson(path, params(1))
        val firstPage = parseResults(first.optJSONArray("results"), filter, "TMDB Search")
        // TMDB caps one page at 20 titles. Pull the next pages concurrently so a
        // search surfaces a browsable result set instead of a single screen;
        // extra pages are best effort and never fail the query as a whole.
        val lastPage = minOf(SEARCH_PAGES, first.optInt("total_pages", 1).coerceAtLeast(1))
        if (lastPage <= 1 || firstPage.size < TMDB_PAGE_SIZE) {
            return availableOnly(firstPage.distinctBy { it.key }.sortedByDescending { it.releaseDate.orEmpty() })
        }
        val extra = coroutineScope {
            (2..lastPage).map { page ->
                async { runCatching { requestJson(path, params(page)) }.getOrNull() }
            }.awaitAll()
        }
        return availableOnly((firstPage + extra.filterNotNull().flatMap {
            parseResults(it.optJSONArray("results"), filter, "TMDB Search")
        }).distinctBy { it.key }.sortedByDescending { it.releaseDate.orEmpty() })
    }

    /**
     * One-page title + year search for an addon card whose own id gave no TMDB
     * record. Only an exact title match is accepted, so the card gets a verified
     * id without a wide search fan-out.
     */
    suspend fun searchByTitleAndYear(title: String, year: String?, type: MediaType): CatalogItem? {
        val query = tmdbTitleQuery(title)
        if (query.length < 2) return null
        val path = if (type == MediaType.MOVIE) "search/movie" else "search/tv"
        val json = requestJson(
            path,
            mapOf(
                "query" to query,
                "include_adult" to settings.includeAdult.toString(),
                "page" to "1"
            )
        )
        val candidates = parseResults(json.optJSONArray("results"), type, "TMDB Search")
        return bestTmdbTitleMatch(title, year, type, candidates)
    }

    suspend fun trending(): List<CatalogItem> {
        val json = requestJson("trending/all/week", emptyMap())
        return availableOnly(
            parseResults(json.optJSONArray("results"), null, "TMDB Trending")
                .sortedByDescending { it.releaseDate.orEmpty() }
        )
    }

    /**
     * Current-year-first discovery for the Home and Library rails. TMDB's popular
     * endpoint leads with all-time popularity, so use a date-descending discover
     * query capped at the end of the current month instead.
     */
    suspend fun discoverLatest(type: MediaType): List<CatalogItem> {
        val path = if (type == MediaType.MOVIE) "discover/movie" else "discover/tv"
        val sort = if (type == MediaType.MOVIE) "primary_release_date.desc" else "first_air_date.desc"
        val dateParam = if (type == MediaType.MOVIE) "primary_release_date.lte" else "first_air_date.lte"
        val endOfMonth = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        }
        val releasedBy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(endOfMonth.time)
        val json = requestJson(
            path,
            mapOf(
                "sort_by" to sort,
                dateParam to releasedBy,
                "page" to "1"
            )
        )
        return availableOnly(
            parseResults(json.optJSONArray("results"), type, "TMDB Latest")
                .sortedByDescending { it.releaseDate.orEmpty() }
        )
    }

    suspend fun discover(path: String, type: MediaType, page: Int = 1): List<CatalogItem> {
        val json = requestJson(path, mapOf("page" to page.toString()))
        return availableOnly(
            parseResults(json.optJSONArray("results"), type, "TMDB")
                .sortedByDescending { it.releaseDate.orEmpty() }
        )
    }

    /**
     * TMDB's "more like this" list for one title. The path differs per media
     * type, and the response carries `media_type: movie` even for TV
     * recommendations, so the type is forced.
     */
    suspend fun recommendations(tmdbId: Int, type: MediaType): List<CatalogItem> {
        val path = if (type == MediaType.MOVIE) "movie/$tmdbId/recommendations"
        else "tv/$tmdbId/recommendations"
        val json = requestJson(path, mapOf("page" to "1"))
        // Current-year titles (first aired or released this year) lead the
        // rail, then the newest date; TMDB's own order breaks the ties.
        return availableOnly(
            parseResults(json.optJSONArray("results"), type, "TMDB Recommendations")
                .distinctBy { it.key }
                .sortedByCurrentYearThenNewest()
        )
    }

    suspend fun preset(category: String): List<CatalogItem> {
        val (path, type) = ImportPresets.tmdbPathFor(category)
            ?: throw TmdbException("Unknown TMDB preset: $category")
        return discover(path, type)
    }

    suspend fun movieDetail(id: Int): CatalogItem {
        val o = try {
            requestJson(
                "movie/$id",
                mapOf("append_to_response" to "release_dates,external_ids,credits,images")
            )
        } catch (t: Throwable) {
            if (UnavailableTitles.isGoneError(t)) unavailable.mark(MediaType.MOVIE, id)
            throw t
        }
        unavailable.clear(MediaType.MOVIE, id)
        return parseMovieDetail(o)
    }

    suspend fun tvDetail(id: Int): CatalogItem {
        val o = try {
            requestJson(
                "tv/$id",
                mapOf("append_to_response" to "content_ratings,external_ids,credits,images")
            )
        } catch (t: Throwable) {
            if (UnavailableTitles.isGoneError(t)) unavailable.mark(MediaType.TV, id)
            throw t
        }
        unavailable.clear(MediaType.TV, id)
        return parseTvDetail(o)
    }

    suspend fun details(tmdbId: Int, type: MediaType): CatalogItem =
        if (type == MediaType.MOVIE) movieDetail(tmdbId) else tvDetail(tmdbId)

    /** True when a detail request answered 404/410 for this id this session. */
    fun isUnavailable(type: MediaType, tmdbId: Int): Boolean = unavailable.isUnavailable(type, tmdbId)

    /**
     * Translates an IMDb id into the one TMDB record it belongs to. Imports and
     * scraped ids can carry a neighbouring card's `tt…`, so an id the app did not
     * receive from TMDB itself is checked here before any addon query runs on it.
     */
    suspend fun findByImdb(imdbId: String, type: MediaType? = null): CatalogItem? {
        val id = imdbId.trim().lowercase()
        if (!StremioAddons.isImdbId(id)) return null
        val o = requestJson("find/$id", mapOf("external_source" to "imdb_id"))
        val movies = parseResults(o.optJSONArray("movie_results"), MediaType.MOVIE, "TMDB Find")
        val shows = parseResults(o.optJSONArray("tv_results"), MediaType.TV, "TMDB Find")
        return when (type) {
            MediaType.MOVIE -> movies.firstOrNull()
            MediaType.TV -> shows.firstOrNull()
            null -> movies.firstOrNull() ?: shows.firstOrNull()
        }
    }

    suspend fun seasonEpisodes(tvId: Int, seasonNumber: Int): List<Episode> {
        val o = requestJson("tv/$tvId/season/$seasonNumber", emptyMap())
        val arr = o.optJSONArray("episodes") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { ep ->
                Episode(
                    number = ep.optInt("episode_number"),
                    title = ep.optString("name", "Episode ${ep.optInt("episode_number")}"),
                    overview = ep.optString("overview"),
                    stillUrl = TmdbImages.still(ep.stringOrNull("still_path")),
                    airDate = ep.stringOrNull("air_date"),
                    runtimeMinutes = ep.intOrNull("runtime")
                )
            }
        }.sortedBy { it.number }
    }

    suspend fun list(listId: String, maxPages: Int = 5): List<CatalogItem> {
        val first = requestJson("list/$listId", mapOf("page" to "1"))
        val totalPages = first.optInt("total_pages", 1).coerceAtLeast(1)
        val pages = totalPages.coerceAtMost(maxPages)
        val items = parseResults(first.optJSONArray("items"), null, "TMDB List").toMutableList()
        for (page in 2..pages) {
            val next = requestJson("list/$listId", mapOf("page" to page.toString()))
            items += parseResults(next.optJSONArray("items"), null, "TMDB List")
        }
        return availableOnly(items.distinctBy { it.key })
    }

    /**
     * Logo URL per TMDB watch-provider id for the US market, from TMDB's
     * `/watch/providers` lists. Best effort: a failed list is skipped and an
     * empty map lets the tiles fall back to plain names.
     */
    suspend fun providerLogos(): Map<Int, String> {
        providerLogoCache?.let { return it }
        val logos = LinkedHashMap<Int, String>()
        for (path in listOf("watch/providers/movie", "watch/providers/tv")) {
            val json = runCatching { requestJson(path, mapOf("watch_region" to "US")) }
                .getOrNull() ?: continue
            val results = json.optJSONArray("results") ?: continue
            for (i in 0 until results.length()) {
                val entry = results.optJSONObject(i) ?: continue
                val id = entry.optInt("provider_id")
                val logo = TmdbImages.providerLogo(entry.stringOrNull("logo_path")) ?: continue
                if (id > 0 && id !in logos) logos[id] = logo
            }
        }
        if (logos.isNotEmpty()) providerLogoCache = logos
        return logos
    }

    /**
     * One page of movies and TV shows carried by a provider in the US catalog.
     * Each type runs its own discover query; one failing type still returns the
     * other. [ProviderPage.hasMore] is true while either type has later pages.
     */
    suspend fun providerTitles(providerId: Int, adult: Boolean, page: Int = 1): ProviderPage {
        if (providerId <= 0 || page !in 1..MAX_DISCOVER_PAGE) {
            return ProviderPage(emptyList(), page, false)
        }
        suspend fun titles(type: MediaType): Pair<List<CatalogItem>, Int> {
            val path = if (type == MediaType.MOVIE) "discover/movie" else "discover/tv"
            val json = requestJson(
                path,
                mapOf(
                    "with_watch_providers" to providerId.toString(),
                    "watch_region" to "US",
                    "sort_by" to "popularity.desc",
                    "include_adult" to adult.toString(),
                    "page" to page.toString()
                )
            )
            val items = parseResults(json.optJSONArray("results"), type, "TMDB Provider")
            return items to json.optInt("total_pages", 0)
        }
        val movies = runCatching { titles(MediaType.MOVIE) }
        val shows = runCatching { titles(MediaType.TV) }
        val combined = mergeProviderTitles(
            movies.getOrNull()?.first.orEmpty(),
            shows.getOrNull()?.first.orEmpty()
        )
        if (combined.isEmpty()) {
            (movies.exceptionOrNull() ?: shows.exceptionOrNull())?.let { throw it }
        }
        val lastPage = minOf(
            maxOf(movies.getOrNull()?.second ?: 0, shows.getOrNull()?.second ?: 0),
            MAX_DISCOVER_PAGE
        )
        return ProviderPage(availableOnly(combined), page, hasMore = page < lastPage)
    }

    suspend fun testConnection(): String {
        val o = requestJson("configuration", emptyMap())
        val imageBase = o.optJSONObject("images")?.optString("secure_base_url").orEmpty()
        if (imageBase.isBlank()) throw TmdbException("TMDB responded, but the configuration payload was empty")
        return "Connected · TMDB API ready"
    }

    /**
     * Cheap local filter: drops titles already confirmed gone (404/410) when
     * their detail was opened in this session. No extra requests are made; the
     * detail fetch itself marks a title unavailable when TMDB answers 404.
     */
    fun keepAvailable(items: List<CatalogItem>): List<CatalogItem> = availableOnly(items)

    private fun availableOnly(items: List<CatalogItem>): List<CatalogItem> = unavailable.filter(items)

    private suspend fun requestJson(path: String, params: Map<String, String>): JSONObject {
        val current = settings
        val proxy = current.proxyBaseUrl.trim().trimEnd('/')
        var proxyFailure: Throwable? = null

        if (proxy.isNotEmpty()) {
            try {
                return execute(buildProxyRequest(proxy, path, params, current.tmdbApiKey))
            } catch (t: Throwable) {
                proxyFailure = t
                if (current.tmdbApiKey.isBlank()) {
                    throw TmdbException("Proxy unreachable (${friendly(t)}). Add a TMDB API key as a fallback.")
                }
            }
        }

        if (current.tmdbApiKey.isBlank()) {
            throw TmdbException(
                if (proxyFailure != null) "Proxy unreachable (${friendly(proxyFailure)})."
                else "Add your TMDB API key (or a proxy URL) in Settings."
            )
        }

        return try {
            execute(buildDirectRequest(path, params, current.tmdbApiKey))
        } catch (t: Throwable) {
            throw TmdbException(friendly(t))
        }
    }

    private fun buildDirectRequest(path: String, params: Map<String, String>, apiKey: String): Request {
        val url = "https://api.themoviedb.org/3".toHttpUrl().newBuilder()
        path.trim('/').split('/').filter { it.isNotBlank() }.forEach { url.addPathSegment(it) }
        params.forEach { (key, value) -> url.addQueryParameter(key, value) }
        if (!params.containsKey("language")) url.addQueryParameter("language", settings.tmdbLanguageTag())
        if (!apiKey.startsWith("eyJ")) {
            url.addQueryParameter("api_key", apiKey)
        }
        val builder = Request.Builder()
            .url(url.build())
            .header("Accept", "application/json")
            .header("User-Agent", Http.BROWSER_USER_AGENT)
        if (apiKey.startsWith("eyJ")) {
            builder.header("Authorization", "Bearer $apiKey")
        }
        return builder.build()
    }

    private fun buildProxyRequest(
        proxy: String,
        path: String,
        params: Map<String, String>,
        apiKey: String
    ): Request {
        val url = "$proxy/api/tmdb".toHttpUrl().newBuilder()
        url.addQueryParameter("path", path.trim('/'))
        params.forEach { (key, value) -> url.addQueryParameter(key, value) }
        if (!params.containsKey("language")) url.addQueryParameter("language", settings.tmdbLanguageTag())
        val builder = Request.Builder()
            .url(url.build())
            .header("Accept", "application/json")
            .header("User-Agent", Http.BROWSER_USER_AGENT)
        if (apiKey.isNotBlank()) builder.header("X-TMDB-Key", apiKey)
        return builder.build()
    }

    private suspend fun execute(request: Request): JSONObject {
        var attempt = 0
        while (true) {
            // Plain data: the reply body is read and the response closed on the
            // OkHttp callback thread, never on the caller's dispatcher.
            // Long-running series carry huge season payloads (1,000+ episodes),
            // so the cap matches the addon resource limit instead of 256 KiB.
            val reply = Http.client.awaitText(request, 4 * 1024 * 1024)
            val code = reply.code
            val body = reply.body
            if (code == 429 && attempt < 2) {
                attempt++
                delay(1_200L * attempt)
                continue
            }
            if (code !in 200..299) {
                val message = runCatching { JSONObject(body).optString("status_message") }.getOrNull()
                throw TmdbException(
                    "TMDB HTTP $code" + if (!message.isNullOrBlank()) ": $message" else ""
                )
            }
            if (body.isBlank()) throw TmdbException("Empty response from TMDB")
            return runCatching { JSONObject(body) }
                .getOrElse { throw TmdbException("Malformed TMDB response") }
        }
    }

    /** Origin countries from `origin_country` or the details endpoint's `production_countries`. */
    private fun originCountries(o: JSONObject): List<String> {
        val origin = o.optJSONArray("origin_country")
        if (origin != null) {
            return (0 until origin.length())
                .mapNotNull { origin.optString(it).takeIf(String::isNotBlank) }
                .distinct()
        }
        val production = o.optJSONArray("production_countries") ?: return emptyList()
        return (0 until production.length())
            .mapNotNull { i ->
                production.optJSONObject(i)?.optString("iso_3166_1")?.takeIf(String::isNotBlank)
            }
            .distinct()
    }

    private fun parseResults(
        results: JSONArray?,
        forcedType: MediaType?,
        source: String
    ): List<CatalogItem> {
        if (results == null) return emptyList()
        return (0 until results.length()).mapNotNull { index ->
            val o = results.optJSONObject(index) ?: return@mapNotNull null
            val mediaType = if (forcedType != null) forcedType else {
                when (o.optString("media_type")) {
                    "movie" -> MediaType.MOVIE
                    "tv" -> MediaType.TV
                    "" -> when {
                        // Some curated lists omit media_type; infer it from the payload shape.
                        o.has("title") || o.has("release_date") -> MediaType.MOVIE
                        o.has("name") || o.has("first_air_date") -> MediaType.TV
                        else -> return@mapNotNull null
                    }
                    // A tagged entry that is not a movie or show (for example a
                    // person from search/multi) must never become a catalog title.
                    else -> return@mapNotNull null
                }
            }
            val id = o.optInt("id")
            if (id <= 0) return@mapNotNull null
            val title = if (mediaType == MediaType.MOVIE) o.optString("title")
            else o.optString("name", o.optString("original_name"))
            val date = if (mediaType == MediaType.MOVIE) o.optString("release_date")
            else o.optString("first_air_date")
            CatalogItem(
                tmdbId = id,
                type = mediaType,
                title = title.ifBlank { "Untitled" },
                year = date.take(4).takeIf { it.length == 4 && it.all(Char::isDigit) },
                releaseDate = date.takeIf { it.isNotBlank() },
                overview = o.optString("overview"),
                posterUrl = TmdbImages.poster(o.stringOrNull("poster_path")),
                backdropUrl = TmdbImages.backdrop(o.stringOrNull("backdrop_path")),
                rating = o.doubleOrNull("vote_average")?.takeIf { it > 0 },
                voteCount = o.intOrNull("vote_count"),
                originalLanguage = o.optString("original_language"),
                originCountries = originCountries(o),
                genres = Genres.names(mediaType, o.optJSONArray("genre_ids")?.let { arr ->
                    (0 until arr.length()).map { arr.optInt(it) }
                }.orEmpty()),
                source = source,
                tmdbLoaded = false
            )
        }
    }

    private fun parseMovieDetail(o: JSONObject): CatalogItem {
        val id = o.optInt("id")
        val genres = Genres.names(MediaType.MOVIE, o.optJSONArray("genres"))
        val cert = movieCertification(o)
        return CatalogItem(
            tmdbId = id,
            type = MediaType.MOVIE,
            title = o.optString("title", "Untitled"),
            year = o.optString("release_date").take(4).takeIf { it.length == 4 },
            releaseDate = o.stringOrNull("release_date"),
            overview = o.optString("overview"),
            tagline = o.optString("tagline"),
            posterUrl = TmdbImages.poster(o.stringOrNull("poster_path")),
            backdropUrl = TmdbImages.backdrop(o.stringOrNull("backdrop_path")),
            imdbId = o.optJSONObject("external_ids")?.optString("imdb_id").orEmpty(),
            rating = o.doubleOrNull("vote_average")?.takeIf { it > 0 },
            voteCount = o.intOrNull("vote_count"),
            certification = cert,
            originalLanguage = o.optString("original_language"),
            originCountries = originCountries(o),
            genres = genres,
            runtimeMinutes = o.intOrNull("runtime"),
            logoUrl = titleLogo(o),
            cast = topCast(o),
            director = crewNames(o, "Director"),
            tmdbLoaded = true,
            source = "TMDB"
        )
    }

    private fun parseTvDetail(o: JSONObject): CatalogItem {
        val id = o.optInt("id")
        val genres = Genres.names(MediaType.TV, o.optJSONArray("genres"))
        val seasons = o.optJSONArray("seasons")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val s = arr.optJSONObject(i) ?: return@mapNotNull null
                val number = s.optInt("season_number", -1)
                if (number < 0) return@mapNotNull null
                Season(
                    number = number,
                    name = s.optString("name", "Season $number"),
                    episodeCount = s.optInt("episode_count"),
                    airDate = s.stringOrNull("air_date"),
                    posterUrl = TmdbImages.poster(s.stringOrNull("poster_path"))
                )
            }.sortedBy { it.number }
        }.orEmpty()
        val runtime = o.optJSONArray("episode_run_time")?.let { arr ->
            if (arr.length() > 0) arr.optInt(0) else null
        }
        return CatalogItem(
            tmdbId = id,
            type = MediaType.TV,
            title = o.optString("name", "Untitled"),
            year = o.optString("first_air_date").take(4).takeIf { it.length == 4 },
            releaseDate = o.stringOrNull("first_air_date"),
            overview = o.optString("overview"),
            tagline = o.optString("tagline"),
            posterUrl = TmdbImages.poster(o.stringOrNull("poster_path")),
            backdropUrl = TmdbImages.backdrop(o.stringOrNull("backdrop_path")),
            imdbId = o.optJSONObject("external_ids")?.optString("imdb_id").orEmpty(),
            rating = o.doubleOrNull("vote_average")?.takeIf { it > 0 },
            voteCount = o.intOrNull("vote_count"),
            certification = tvCertification(o),
            originalLanguage = o.optString("original_language"),
            originCountries = originCountries(o),
            genres = genres,
            runtimeMinutes = runtime,
            logoUrl = titleLogo(o),
            cast = topCast(o),
            director = tvCreator(o),
            seasons = seasons,
            tmdbLoaded = true,
            source = "TMDB"
        )
    }

    /** TMDB's `credits.cast` arrives in billing order; the first eight are enough for a detail page. */
    private fun topCast(o: JSONObject, limit: Int = 8): List<String> {
        val cast = o.optJSONObject("credits")?.optJSONArray("cast") ?: return emptyList()
        return (0 until cast.length().coerceAtMost(limit))
            .mapNotNull { i -> cast.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() } }
    }

    private fun crewNames(o: JSONObject, job: String): String {
        val crew = o.optJSONObject("credits")?.optJSONArray("crew") ?: return ""
        val names = mutableListOf<String>()
        for (i in 0 until crew.length()) {
            val member = crew.optJSONObject(i) ?: continue
            if (!member.optString("job").equals(job, ignoreCase = true)) continue
            val name = member.optString("name")
            if (name.isNotBlank() && name !in names) names += name
        }
        return names.take(3).joinToString(", ")
    }

    private fun tvCreator(o: JSONObject): String =
        o.optJSONArray("created_by")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }
            }.distinct().take(3).joinToString(", ")
        }.orEmpty()

    /** Prefer a logo in the content language, then English, then the best voted. */
    private fun titleLogo(o: JSONObject): String? {
        val logos = o.optJSONObject("images")?.optJSONArray("logos") ?: return null
        val candidates = (0 until logos.length()).mapNotNull { i ->
            val logo = logos.optJSONObject(i) ?: return@mapNotNull null
            val path = logo.stringOrNull("file_path") ?: return@mapNotNull null
            Triple(path, logo.optString("iso_639_1"), logo.optDouble("vote_average", 0.0))
        }
        val wanted = settings.contentLanguage.ifBlank { "en" }
        val best = candidates.firstOrNull { it.second == wanted && it.third >= 0 }
            ?: candidates.firstOrNull { it.second == "en" && it.third >= 0 }
            ?: candidates.maxByOrNull { it.third }
        return TmdbImages.logo(best?.first)
    }

    /** Prefer the selected content region, then the US rating, then whatever exists. */
    private fun movieCertification(o: JSONObject): String? {
        val results = o.optJSONObject("release_dates")?.optJSONArray("results") ?: return null
        val wanted = settings.contentCountry.ifBlank { "US" }
        val releases = mutableListOf<JSONObject>()
        for (i in 0 until results.length()) {
            val entry = results.optJSONObject(i) ?: continue
            val dates = entry.optJSONArray("release_dates") ?: continue
            for (j in 0 until dates.length()) {
                val date = dates.optJSONObject(j) ?: continue
                val cert = date.optString("certification")
                if (cert.isNotBlank()) {
                    releases += JSONObject()
                        .put("country", entry.optString("iso_3166_1"))
                        .put("cert", cert)
                }
            }
        }
        return releases.firstOrNull { it.optString("country") == wanted }
            ?.optString("cert")
            ?: releases.firstOrNull { it.optString("country") == "US" }
                ?.optString("cert")
            ?: releases.firstOrNull()?.optString("cert")
    }

    private fun tvCertification(o: JSONObject): String? {
        val results = o.optJSONObject("content_ratings")?.optJSONArray("results") ?: return null
        val wanted = settings.contentCountry.ifBlank { "US" }
        val ratings = (0 until results.length()).mapNotNull { i ->
            results.optJSONObject(i)?.let { it.optString("iso_3166_1") to it.optString("rating") }
        }
        return (ratings.firstOrNull { it.first == wanted } ?: ratings.firstOrNull { it.first == "US" })
            ?.second
            ?.takeIf { it.isNotBlank() }
    }

    private fun friendly(t: Throwable): String = when (t) {
        is TmdbException -> t.message ?: "TMDB request failed"
        is UnknownHostException -> "no network or DNS failure"
        is SocketTimeoutException -> "request timed out"
        is IOException -> t.message ?: "network error"
        else -> t.message ?: t.javaClass.simpleName
    }
}
