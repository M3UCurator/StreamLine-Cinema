package com.streamline.cinema.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.Collections
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ImportResult(val sourceName: String, val total: Int, val added: Int)

data class SyncResult(val added: Int, val failedSources: Int)

/** Merged EPG data plus one readable line per guide URL that failed. */
data class EpgLoad(
    val guide: EpgGuide = EpgGuide.EMPTY,
    val failures: List<String> = emptyList(),
    /** Source id → shift that detection applied on this load, for the settings row. */
    val autoShifts: Map<String, Int> = emptyMap(),
    /** Combined keep/skip/malformed counts across every guide that answered. */
    val report: PlaylistReport? = null
)

private data class GuideRequest(val source: IptvSource, val url: String, val headers: Map<String, String>)

/**
 * Catalog shapes that are not live feeds: video rows and the music namespaces a
 * music manifest publishes. Live addons never use these, so a music addon left
 * in Settings does not fill the Live tab with unbrowsable catalogs.
 */
private val NON_LIVE_CATALOG_TYPES =
    setOf("movie", "series", "music", "track", "album", "artist", "playlist")

private data class GuideResult(
    val guide: EpgGuide? = null,
    val sourceId: String = "",
    val autoShift: Int? = null,
    val failure: String? = null,
    val report: PlaylistReport? = null
)

/** Upper bound for one addon's part of the playable-source search. */
private const val ADDON_SEARCH_TIMEOUT_MS = 20_000L
/** Short links resolved per addon reply; each one costs a round trip. */
private const val MAX_KIND_DISCOVERIES = 4
private const val GUIDE_TIMEOUT_MS = 120_000L
/** Probes per channel: dead links queue up to 10 s each before failover. */
private const val MAX_LIVE_PROBES = 6
private const val MAX_LIVE_PAGES = 2
private const val LIVE_RESOLVE_TIMEOUT_MS = 20_000L
private const val LIVE_PREFETCH_TTL_MS = 90_000L
private const val MAX_CACHED_LIVE_STREAMS = 6
/** A full M3U refresh is reused inside this window; 429s park it longer. */
private const val IPTV_PLAYLIST_MIN_REFRESH_MS = 60_000L
private const val IPTV_PLAYLIST_MAX_BACKOFF_MS = 30 * 60_000L

class CinemaRepository(
    context: Context,
    val settingsStore: SettingsStore,
    val libraryStore: LibraryStore,
    val iptvStore: IptvStore,
    val guideIndexStore: GuideIndexStore
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tmdb = TmdbClient(settingsStore)
    private val tmdbApi = TmdbApiService(settingsStore)
    private val playingTodayCache = PlayingTodayCache(appContext)
    private val mdbList = MdbListClient()
    private val iptvClient = IptvClient(appContext) { settingsStore.settings.value.lowRamOverride }
    private val mergedEpgCap: Int
        get() = DeviceProfile.mergedEpgProgramCap(settingsStore.settings.value.lowRamOverride ?: DeviceProfile.isLowRam(appContext))
    private val failedItems: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    // Title identity used for addon lookups, keyed by the item's own key plus its
    // stored id. Every entry is a TMDB-confirmed pair: the TMDB record the item
    // resolved to and the IMDb id TMDB publishes for that same record.
    private val verifiedIdentities = ConcurrentHashMap<String, CatalogItem>()

    // A resolved live channel stays warm for a short window so OSD prefetch and
    // the next tune share one round trip. Provider tokens expire quickly, so a
    // stale entry is dropped and re-resolved instead of handed to the player.
    private val liveStreams = LiveStreamHub { channel ->
        withTimeoutOrNull(LIVE_RESOLVE_TIMEOUT_MS) { resolveLiveStream(channel) }
    }
    private val iptvRefreshPacer = RefreshPacer(
        IPTV_PLAYLIST_MIN_REFRESH_MS,
        IPTV_PLAYLIST_MAX_BACKOFF_MS
    )

    private val _enrichingTitle = MutableStateFlow<String?>(null)
    val enrichingTitle: StateFlow<String?> = _enrichingTitle.asStateFlow()

    private val _lastEnrichmentError = MutableStateFlow<String?>(null)
    val lastEnrichmentError: StateFlow<String?> = _lastEnrichmentError.asStateFlow()

    /** Addon manifests fetched this session, keyed by normalized addon url. */
    private val addonManifestCache = ConcurrentHashMap<String, AddonManifest>()

    /** TMDB records resolved for addon IMDb ids, keyed by media type and IMDb id. */
    private val addonRecordCache = ConcurrentHashMap<String, CatalogItem>()

    /** TMDB details fetched to fill bare addon catalog cards, keyed by media type and TMDB id. */
    private val addonMetadataCache = ConcurrentHashMap<String, CatalogItem>()

    /** Title + year matches for addon ids that did not resolve, keyed by type, title and year. */
    private val addonTitleMatchCache = ConcurrentHashMap<String, CatalogItem>()

    /** Title + year lookups that found no match this session. */
    private val addonTitleMatchMisses: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    init {
        startEnrichmentQueue()
    }

    private fun startEnrichmentQueue() {
        scope.launch {
            while (isActive) {
                val pending = libraryStore.items.value.firstOrNull {
                    !it.tmdbLoaded && it.tmdbId > 0 && !failedItems.contains(it.key)
                }
                if (pending == null) {
                    delay(2_000)
                    continue
                }
                if (!settingsStore.settings.value.hasTmdbAccess) {
                    delay(5_000)
                    continue
                }
                _enrichingTitle.value = pending.title
                try {
                    libraryStore.replace(enrichItem(pending))
                    failedItems.remove(pending.key)
                    _lastEnrichmentError.value = null
                } catch (t: Throwable) {
                    failedItems.add(pending.key)
                    _lastEnrichmentError.value = "${pending.title}: ${t.message ?: "metadata lookup failed"}"
                } finally {
                    _enrichingTitle.value = null
                }
                delay(180)
            }
        }
    }

    private suspend fun enrichItem(item: CatalogItem): CatalogItem {
        val detail = tmdb.details(item.tmdbId, item.type)
        var enriched = detail.copy(
            source = item.source,
            addedAt = item.addedAt,
            streamUrl = item.streamUrl
        )
        if (item.type == MediaType.TV) {
            val storedUrls = libraryStore.items.value
                .firstOrNull { it.key == item.key }
                ?.seasons.orEmpty()
                .flatMap { season ->
                    season.episodes.mapNotNull { episode ->
                        episode.streamUrl.takeIf { it.isNotBlank() }
                            ?.let { (season.number to episode.number) to it }
                    }
                }
                .toMap()
            val seasons = mutableListOf<Season>()
            for (season in detail.seasons.take(30)) {
                val episodes = runCatching {
                    tmdb.seasonEpisodes(item.tmdbId, season.number)
                }.getOrDefault(emptyList())
                seasons += season.copy(
                    episodes = episodes.map { episode ->
                        episode.copy(streamUrl = storedUrls[season.number to episode.number].orEmpty())
                    },
                    episodeCount = if (season.episodeCount > 0) season.episodeCount else episodes.size
                )
                delay(90)
            }
            enriched = enriched.copy(seasons = seasons.ifEmpty { detail.seasons })
        }
        return enriched.copy(tmdbLoaded = true)
    }

    suspend fun loadDetails(tmdbId: Int, type: MediaType): CatalogItem {
        val detail = tmdb.details(tmdbId, type)
        val stored = libraryStore.findByTmdbId(tmdbId, type)
        return if (stored != null) mergeWithStored(detail, stored) else detail
    }

    suspend fun loadSeasonEpisodes(item: CatalogItem, seasonNumber: Int): List<Episode> {
        val season = item.seasons.firstOrNull { it.number == seasonNumber }
        val cached = season?.episodes.orEmpty()
        // Cached rows from imports/addons may lack stills and overviews, and a
        // cached season can miss episodes that aired after it was fetched.
        if (season != null && season.episodesAreFresh(todayStamp())) {
            return cached
        }
        val fetched = tmdb.seasonEpisodes(item.tmdbId, seasonNumber)
        if (libraryStore.findByKey(item.key) != null) {
            val existing = item.seasons.firstOrNull { it.number == seasonNumber }
            val season = (existing ?: Season(seasonNumber, "Season $seasonNumber", fetched.size))
                .copy(episodes = fetched, episodeCount = fetched.size)
            libraryStore.updateSeasons(item.key, listOf(season))
        }
        return fetched
    }

    private fun mergeWithStored(detail: CatalogItem, stored: CatalogItem): CatalogItem {
        val today = todayStamp()
        val seasons = detail.seasons.map { season ->
            val cached = stored.seasons.firstOrNull { it.number == season.number }
            if (cached != null && cached.episodes.isNotEmpty() && cached.episodesAreFresh(today)) {
                season.copy(episodes = cached.episodes, episodeCount = maxOf(season.episodeCount, cached.episodeCount))
            } else season
        }
        return detail.copy(
            source = stored.source,
            addedAt = stored.addedAt,
            seasons = seasons.ifEmpty { stored.seasons },
            streamUrl = detail.streamUrl.ifBlank { stored.streamUrl }
        )
    }

    suspend fun search(query: String, filter: MediaType?, adult: Boolean): List<CatalogItem> =
        tmdb.search(query, filter, adult)

    suspend fun recommendations(tmdbId: Int, type: MediaType): List<CatalogItem> =
        tmdb.recommendations(tmdbId, type)

    /** Logo URL per TMDB provider id for the Home "Browse by Provider" row. */
    suspend fun providerLogos(): Map<Int, String> = tmdb.providerLogos()

    /** One page of movies and TV shows a provider carries in the US catalog. */
    suspend fun providerTitles(providerId: Int, page: Int = 1): ProviderPage =
        tmdb.providerTitles(providerId, settingsStore.settings.value.includeAdult, page)

    suspend fun trending(): List<CatalogItem> = tmdb.trending()

    suspend fun genres(force: Boolean = false): GenreCatalog = tmdbApi.genres(force)

    suspend fun discoverBrowse(
        filter: MediaType?,
        genres: Set<String>,
        adult: Boolean,
        sort: GenreSort
    ): List<CatalogItem> =
        tmdb.keepAvailable(tmdbApi.discoverBrowse(filter, genres, adult, sort))

    suspend fun keywordTitles(query: String, filter: MediaType?, adult: Boolean): List<CatalogItem> =
        tmdb.keepAvailable(tmdbApi.keywordTitles(query, filter, adult))

    suspend fun discover(presetCategory: String): List<CatalogItem> =
        rankByLanguage(
            tmdb.preset(presetCategory),
            settingsStore.settings.value.effectiveRankingLanguage()
        )

    suspend fun topMovies(): List<CatalogItem> = tmdb.discoverLatest(MediaType.MOVIE)

    suspend fun topShows(): List<CatalogItem> = tmdb.discoverLatest(MediaType.TV)

    suspend fun topRatedShows(): List<CatalogItem> = tmdb.discover("tv/top_rated", MediaType.TV)

    /**
     * TV shows airing today. The result is cached on disk by profile id and
     * today's date (Africa/Johannesburg), so reopening Home makes no TMDB
     * request until the next day; [force] skips the cache read.
     */
    suspend fun playingToday(profileId: String, force: Boolean = false): List<CatalogItem> {
        val today = playingTodayDate()
        if (!force) {
            playingTodayCache.read(today, profileId)?.let {
                return tmdb.keepAvailable(it).sortedByCurrentYearThenNewest()
            }
        }
        // Current-year shows (first aired this year) lead the row, then the
        // newest first air date; TMDB's popularity order breaks the ties.
        val fetched = tmdb.keepAvailable(tmdbApi.playingToday(today))
            .sortedByCurrentYearThenNewest()
        if (fetched.isNotEmpty()) playingTodayCache.write(today, profileId, fetched)
        return fetched
    }

    suspend fun testTmdb(): String = tmdb.testConnection()

    suspend fun importUrl(
        rawUrl: String,
        recordSource: Boolean = true,
        onStatus: (String) -> Unit = {}
    ): ImportResult {
        val url = rawUrl.trim()
        if (url.isBlank()) throw IOException("Enter an import URL or choose a preset")
        val settings = settingsStore.settings.value
        val proxy = settings.proxyBaseUrl.trim().trimEnd('/')
        val preset = ImportPresets.forUrl(url)
        val category = ImportPresets.categoryOf(url)
        val sourceName = preset?.name ?: ImportPresets.friendlyName(url)

        onStatus("Fetching $sourceName…")
        val items = when {
            url.contains("/api/tmdb-presets") -> {
                val resolvedCategory = category
                    ?: throw IOException("TMDB preset URL is missing ?category=")
                val hint = ImportPresets.tmdbPathFor(resolvedCategory)?.second
                if (proxy.isNotEmpty()) {
                    val body = fetchText(
                        "$proxy/api/tmdb-presets?category=" + URLEncoder.encode(resolvedCategory, "UTF-8")
                    )
                    CatalogNormalizer.parseJson(body, hint)
                } else {
                    tmdb.preset(resolvedCategory)
                }
            }

            ImportPresets.tmdbListId(url) != null -> {
                if (!settings.hasTmdbAccess) {
                    throw IOException(
                        "TMDB access is offline. Add an API key or proxy URL in Settings to import lists."
                    )
                }
                tmdb.list(ImportPresets.tmdbListId(url)!!)
            }

            url.contains("mdblist.com/lists/") -> {
                if (proxy.isNotEmpty()) {
                    val body = fetchText(
                        "$proxy/api/mdblist/parse?url=" + URLEncoder.encode(url, "UTF-8")
                    )
                    CatalogNormalizer.parseJson(body)
                } else {
                    mdbList.parse(url, settings.includeAdult)
                }
            }

            url.startsWith("http") -> {
                val body = if (proxy.isNotEmpty()) {
                    fetchText("$proxy/api/proxy?url=" + URLEncoder.encode(url, "UTF-8"))
                } else {
                    fetchText(url)
                }
                if (body.trimStart().startsWith("<")) {
                    throw IOException(
                        "That address returned a web page, not a catalog. Use a TMDB list " +
                            "(themoviedb.org/list/…), an MDBList link, or a JSON manifest."
                    )
                }
                CatalogNormalizer.parseJson(body, ImportPresets.tmdbPathFor(category.orEmpty())?.second)
            }

            else -> throw IOException("Unsupported import URL. Use a preset, MDBList link, or https JSON manifest.")
        }

        if (items.isEmpty()) throw IOException("No titles were found at this source")

        onStatus("Normalizing ${items.size} titles…")
        val normalized = items.map { it.copy(source = sourceName) }
        val added = libraryStore.addAll(normalized)

        val syncable = url.startsWith("http") || url.contains("/api/tmdb-presets")
        if (recordSource && syncable) {
            val kind = when {
                preset?.kind == PresetKind.MDBLIST || url.contains("mdblist.com") -> "MDBList"
                url.contains("/api/tmdb-presets") || ImportPresets.tmdbListId(url) != null -> "TMDB"
                else -> "JSON"
            }
            libraryStore.upsertSource(
                ImportSource(
                    name = sourceName,
                    url = url,
                    kind = kind,
                    lastSync = System.currentTimeMillis(),
                    itemCount = normalized.size
                )
            )
        }
        return ImportResult(sourceName, normalized.size, added)
    }

    suspend fun importSingle(item: CatalogItem): CatalogItem {
        val detailed = runCatching {
            tmdb.details(item.tmdbId, item.type)
        }.getOrDefault(item)
        val prepared = detailed.copy(
            source = "Cinema Playroom",
            addedAt = System.currentTimeMillis(),
            tmdbLoaded = detailed.type == MediaType.MOVIE
        )
        libraryStore.addAll(listOf(prepared))
        return prepared
    }

    suspend fun importPastedJson(text: String): ImportResult {
        val items = CatalogNormalizer.parseJson(text)
        if (items.isEmpty()) throw IOException("No TMDB items were found in this JSON")
        val normalized = items.map { it.copy(source = "JSON Manifest") }
        val added = libraryStore.addAll(normalized)
        return ImportResult("JSON Manifest", normalized.size, added)
    }

    suspend fun syncAllSources(onStatus: (String) -> Unit = {}): SyncResult {
        var added = 0
        var failures = 0
        val sources = libraryStore.sources.value.filter {
            it.url.startsWith("http") || it.url.contains("/api/tmdb-presets")
        }
        for (source in sources) {
            try {
                onStatus("Syncing ${source.name}…")
                val result = importUrl(source.url, recordSource = false)
                added += result.added
                libraryStore.upsertSource(
                    source.copy(
                        lastSync = System.currentTimeMillis(),
                        itemCount = result.total
                    )
                )
            } catch (t: Throwable) {
                failures++
            }
            delay(120)
        }
        onStatus("Sync complete · +$added titles")
        return SyncResult(added, failures)
    }

    fun playbackPlan(
        item: CatalogItem,
        season: Int? = null,
        episode: Int? = null,
        episodeTitle: String? = null
    ): PlaybackPlan {
        // Never invent S1E1 for a series: an unknown episode means no stream
        // and no resume row, not the first episode of the show. The player's
        // 0/0 "nothing selected" sentinel collapses to null here.
        val resolvedSeason = if (item.isSeries) season?.takeIf { it >= 0 } else null
        val resolvedEpisode = if (item.isSeries) episode?.takeIf { it >= 1 } else null
        val options = playbackOptions(item, resolvedSeason, resolvedEpisode)
        val progressKey = item.playbackKey(resolvedSeason, resolvedEpisode)
        val start = if (item.isSeries && (resolvedSeason == null || resolvedEpisode == null)) 0L
        else libraryStore.progressFor(progressKey)?.positionMs ?: 0L
        val subtitle = when {
            item.type == MediaType.MOVIE -> listOfNotNull(item.yearLabel.takeIf { it.isNotBlank() },
                item.runtimeMinutes?.let { "${it} min" }).joinToString(" · ")
            resolvedSeason != null && resolvedEpisode != null -> buildString {
                append("S${resolvedSeason} E${resolvedEpisode}")
                if (!episodeTitle.isNullOrBlank()) append(" · $episodeTitle")
            }
            else -> "Episode not selected"
        }
        return PlaybackPlan(
            itemKey = item.key,
            tmdbId = item.tmdbId,
            type = item.type,
            title = item.title,
            subtitle = subtitle,
            posterUrl = item.posterUrl,
            season = resolvedSeason,
            episode = resolvedEpisode,
            progressKey = progressKey,
            startPositionMs = start,
            options = options
        )
    }

    fun playbackOptions(item: CatalogItem, season: Int?, episode: Int?): List<PlaybackOption> {
        val own = ownStreamUrl(item, season, episode) ?: return emptyList()
        // Catalog links may carry `|Header=value&…`; split it before playback.
        val parsed = StreamUrls.parse(own)
        return if (parsed.url.isNotBlank() && StreamUrls.isDirectMedia(parsed.url)) {
            val fileName = parsed.url.substringAfterLast('/').substringBefore('?')
            listOf(
                PlaybackOption(
                    name = "Catalog stream",
                    url = parsed.url,
                    headers = parsed.headers,
                    meta = StreamPresentation.parse("Catalog", null, fileName)
                )
            )
        } else {
            emptyList()
        }
    }

    private fun ownStreamUrl(item: CatalogItem, season: Int?, episode: Int?): String? {
        if (!item.isSeries) return item.streamUrl.takeIf { it.isNotBlank() }
        // No episode context means no single correct stream; guessing S1E1 is
        // what silently played the wrong episode.
        if (season == null || episode == null) return null
        return item.seasons.firstOrNull { it.number == season }
            ?.episodes
            ?.firstOrNull { it.number == episode }
            ?.streamUrl
            ?.takeIf { it.isNotBlank() }
    }

    fun primaryStreamFor(item: CatalogItem, season: Int? = null, episode: Int? = null): String? =
        playbackOptions(item, season, episode).firstOrNull()?.url

    /**
     * The identity addon queries run on. TMDB is the authority for both ids: a
     * title opened from TMDB is re-read from its own record so only the `tt…` id
     * that record publishes is used, and an imported `tt…`-only record is
     * translated through `/find` so the search runs on the TMDB id it really
     * belongs to. A stored id is kept only when TMDB cannot be reached, and only
     * for records TMDB itself enriched, so a borrowed id never becomes the query.
     */
    private suspend fun verifiedIdentity(item: CatalogItem): CatalogItem {
        val stored = item.imdbId.trim().lowercase()
        val cacheKey = "${item.key}|$stored"
        verifiedIdentities[cacheKey]?.let { return it }
        val translated = if (item.tmdbId > 0) {
            try {
                tmdb.details(item.tmdbId, item.type)
                    .takeIf { it.tmdbId == item.tmdbId && it.type == item.type }
                    ?.let { detail -> item.copy(imdbId = detail.imdbId) }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                null
            }
        } else {
            try {
                tmdb.findByImdb(stored, item.type)
                    // `/find` answered for this exact id, so it is the translation.
                    ?.let { found -> item.copy(tmdbId = found.tmdbId, type = found.type, imdbId = stored) }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                null
            }
        }
        val identity = (translated ?: item.copy(
            imdbId = stored.takeIf {
                StremioAddons.canQueryStoredImdb(it, item.tmdbLoaded, item.source)
            }.orEmpty()
        )).let { settled ->
            settled.copy(
                imdbId = settled.imdbId.trim().lowercase()
                    .takeIf(StremioAddons::isImdbId)
                    .orEmpty()
            )
        }
        verifiedIdentities[cacheKey] = identity
        return identity
    }

    /**
     * Full playable-source search. Every source the app can reach — the catalog's
     * own direct link plus each enabled addon — is probed and reported as a
     * [StreamSearchStep]; only after all of them answer does the flow emit
     * [StreamSearchEvent.Finished], so the player never declares "No playable
     * streams" while a source is still being searched.
     */
    fun searchPlayableStreams(
        item: CatalogItem,
        season: Int? = null,
        episode: Int? = null
    ): Flow<StreamSearchEvent> = channelFlow {
        val steps = Collections.synchronizedList(mutableListOf<StreamSearchStep>())
        fun report(step: StreamSearchStep) {
            steps += step
            trySend(StreamSearchEvent.Step(step))
        }

        val own = ownStreamUrl(item, season, episode)
        val ownMedia = own?.let { StreamUrls.parse(it) }
        if (ownMedia != null && ownMedia.url.isNotBlank() && StreamUrls.isDirectMedia(ownMedia.url)) {
            report(
                StreamSearchStep(
                    key = "catalog",
                    label = "Catalog stream",
                    phase = StreamSearchPhase.FOUND,
                    found = 1,
                    detail = Uri.parse(ownMedia.url).host ?: "direct link"
                )
            )
        } else {
            report(
                StreamSearchStep(
                    key = "catalog",
                    label = "Catalog stream",
                    phase = StreamSearchPhase.EMPTY,
                    detail = when {
                        item.isSeries && (season == null || season < 0 || episode == null || episode < 1) ->
                            "no episode selected"
                        own.isNullOrBlank() -> "no media link attached"
                        else -> "link is not a direct media URL"
                    }
                )
            )
        }

        val addons = settingsStore.settings.value.addons.filter { it.enabled && it.url.isNotBlank() }
        // Subtitle-only addons do not provide playable streams; keep them out
        // of the stream search so they cannot trigger a source switch.
        val manifests = addons.associateWith { addon -> runCatching { cachedManifest(addon) }.getOrNull() }
        val streamAddons = AddonFilters.streamAddons(addons, manifests)
        if (streamAddons.isEmpty()) {
            report(
                StreamSearchStep(
                    key = "addons",
                    label = "Stremio addons",
                    phase = StreamSearchPhase.EMPTY,
                    detail = "none registered in Settings"
                )
            )
            send(StreamSearchEvent.Finished(emptyList(), steps.toList()))
            return@channelFlow
        }

        val identity = verifiedIdentity(item)
        val type = if (identity.isSeries) "series" else "movie"
        val searchUserAgent = settingsStore.settings.value.userAgentString
        val ids = StremioAddons.contentIds(identity, season, episode)
        // A series without an episode cannot be searched without inventing S1E1,
        // and a title TMDB cannot place has no trustworthy id to search at all.
        if (ids.isEmpty()) {
            report(
                StreamSearchStep(
                    key = "addons",
                    label = "Stremio addons",
                    phase = StreamSearchPhase.EMPTY,
                    detail = if (identity.tmdbId <= 0) {
                        "title not found on TMDB"
                    } else {
                        "series episode not selected"
                    }
                )
            )
            send(StreamSearchEvent.Finished(emptyList(), steps.toList()))
            return@channelFlow
        }
        val sources = streamAddons.mapIndexed { index, addon ->
            Triple("addon:$index:${addon.url}", addon.name.ifBlank { "Addon ${index + 1}" }, addon)
        }
        sources.forEach { (key, label, _) ->
            report(StreamSearchStep(key = key, label = label, phase = StreamSearchPhase.SEARCHING))
        }

        val foundOptions = Collections.synchronizedList(mutableListOf<PlaybackOption>())
        coroutineScope {
            sources.map { (key, label, addon) ->
                launch(Dispatchers.IO) {
                    var lastError: Throwable? = null
                    var mismatched = 0
                    var otherTitle = 0
                    val playable = mutableListOf<PlaybackOption>()
                    val completed = withTimeoutOrNull(ADDON_SEARCH_TIMEOUT_MS) {
                        for (id in ids) {
                            try {
                                val streams = StremioAddons.fetchStreams(addon.url, type, id)
                                // A source that names another season/episode is a
                                // different title's link and never reaches the player.
                                val matched = streams.filter {
                                    StremioAddons.streamMatchesRequest(it, identity.isSeries, season, episode)
                                }
                                mismatched += streams.size - matched.size
                                // The label must also agree on what is playing.
                                // An indexer can answer an id with a neighbour
                                // ("Heart of the Beast" for "The Beast"), and a
                                // series label can name another show before an
                                // SxxExx that happens to match.
                                val verified = matched.filterNot {
                                    if (identity.isSeries) {
                                        StremioAddons.streamNamesAnotherShow(it, identity.title)
                                    } else {
                                        StremioAddons.streamNamesAnotherTitle(it, identity.title)
                                    }
                                }
                                otherTitle += matched.size - verified.size
                                if (verified.isNotEmpty()) {
                                    playable += verified.mapNotNull {
                                        it.toPlaybackOption(label, addon.logo)
                                    }.mapIndexed { index, option ->
                                        // A short link or token endpoint tells the
                                        // player nothing, and HLS variants would
                                        // resolve against the short link, so the
                                        // first few unknown-format sources are
                                        // walked once here. The cap keeps a large
                                        // addon reply from paying it per link.
                                        if (index < MAX_KIND_DISCOVERIES &&
                                            StreamUrls.needsKindDiscovery(option.url)
                                        ) {
                                            val resolved = StremioAddons.resolveSource(
                                                option.url,
                                                option.headers,
                                                searchUserAgent
                                            )
                                            option.copy(
                                                url = resolved.url,
                                                streamKind = resolved.kind ?: option.streamKind,
                                                kindChecked = true
                                            )
                                        } else {
                                            option
                                        }
                                    // A link this session already saw answer
                                    // 404/410 stays out of the picker; the loop
                                    // moves on to the next id and addon instead.
                                    }.filterNot { SessionUrlMemory.isUnavailable(it.url) }
                                    if (playable.isNotEmpty()) break
                                }
                            } catch (c: CancellationException) {
                                throw c
                            } catch (t: Throwable) {
                                lastError = t
                            }
                        }
                    } != null

                    val episodeNote = if (mismatched > 0) " · $mismatched wrong episode" else ""
                    val titleNote = if (otherTitle > 0) {
                        " · $otherTitle other " + (if (otherTitle == 1) "title" else "titles")
                    } else ""
                    val step = when {
                        playable.isNotEmpty() -> {
                            foundOptions += playable
                            StreamSearchStep(
                                key = key,
                                label = label,
                                phase = StreamSearchPhase.FOUND,
                                found = playable.size,
                                detail = "${playable.size} playable$episodeNote$titleNote"
                            )
                        }
                        lastError != null -> StreamSearchStep(
                            key = key,
                            label = label,
                            phase = StreamSearchPhase.FAILED,
                            detail = friendlySearchError(lastError!!)
                        )
                        !completed -> StreamSearchStep(
                            key = key,
                            label = label,
                            phase = StreamSearchPhase.FAILED,
                            detail = "no answer within ${ADDON_SEARCH_TIMEOUT_MS / 1000} s"
                        )
                        else -> StreamSearchStep(
                            key = key,
                            label = label,
                            phase = StreamSearchPhase.EMPTY,
                            // Naming the rejection keeps "no streams" from hiding
                            // an addon that only had another episode's or another
                            // title's links.
                            detail = "no playable streams$episodeNote$titleNote"
                        )
                    }
                    report(step)
                }
            }.joinAll()
        }

        send(
            StreamSearchEvent.Finished(
                // Every distinct stream each source answered with reaches the
                // picker; only the exact same link found twice is collapsed.
                options = foundOptions.distinctBy { it.url },
                steps = steps.toList()
            )
        )
    }

    private fun friendlySearchError(t: Throwable): String {
        val raw = (t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName).trim()
        // Addon error bodies are HTML/JSON noise; the status line is the useful part.
        return if (raw.startsWith("HTTP ") && raw.contains(" from addon")) {
            raw.substringBefore(" from addon") + " from addon"
        } else {
            raw.take(90)
        }
    }

    /** Online subtitles offered by enabled addons for this title. */
    suspend fun addonSubtitles(
        item: CatalogItem,
        season: Int? = null,
        episode: Int? = null,
        languages: List<String> = emptyList()
    ): List<AddonSubtitle> {
        val addons = settingsStore.settings.value.addons.filter { it.enabled && it.url.isNotBlank() }
        // Only addons that declare a subtitles resource contribute tracks; stream
        // addons that merely answer /subtitles are ignored to avoid tying
        // captions to another source.
        val manifests = addons.associateWith { addon -> runCatching { cachedManifest(addon) }.getOrNull() }
        val subtitleAddons = AddonFilters.subtitleAddons(addons, manifests)
        // A viewer who has not added a subtitle addon still gets captions: the
        // built-in OpenSubtitles endpoint joins whatever is configured.
        val sources = StremioAddons.subtitleSources(subtitleAddons.map { it.url })
        // Subtitle ids must belong to this title too; an unverified stored `tt…`
        // would list another title's tracks over the video.
        val identity = verifiedIdentity(item)
        val type = if (identity.isSeries) "series" else "movie"
        val ids = StremioAddons.contentIds(identity, season, episode)
        if (ids.isEmpty()) return emptyList()
        val query = ids.firstNotNullOfOrNull { SubtitleHandler.parse(it) }
        val settings = settingsStore.settings.value
        val collected = coroutineScope {
            val fromAddons = sources.map { source ->
                async(Dispatchers.IO) {
                    ids.firstNotNullOfOrNull { id ->
                        runCatching { StremioAddons.fetchSubtitles(source, type, id) }
                            .getOrDefault(emptyList())
                            .takeIf { it.isNotEmpty() }
                    }.orEmpty()
                }
            }
            val fromProviders = async(Dispatchers.IO) {
                query?.let {
                    runCatching { SubtitleHandler.fetch(it, settings, languages) }.getOrDefault(emptyList())
                }.orEmpty()
            }
            fromAddons.awaitAll().flatten() + fromProviders.await()
        }
        return collected
            .distinctBy { it.url }
            .sortedBy { if (it.lang.startsWith("en", ignoreCase = true)) 0 else 1 }
            .take(60)
    }

    private val addonCatalogSkip = mutableMapOf<String, Int>()
    private val addonCatalogExhausted = mutableSetOf<String>()

    fun resetAddonCatalogPagination(type: MediaType? = null) {
        if (type == null) {
            addonCatalogSkip.clear()
            addonCatalogExhausted.clear()
        } else {
            val prefix = "${type.name}|"
            val keys = addonCatalogSkip.keys.filter { it.startsWith(prefix) }
            keys.forEach { addonCatalogSkip.remove(it) }
            val exhausted = addonCatalogExhausted.filter { it.startsWith(prefix) }
            addonCatalogExhausted.removeAll(exhausted)
        }
    }

    suspend fun addonCatalogItems(type: MediaType, extras: Map<String, String> = emptyMap()): List<CatalogItem> {
        val wantedTypes = if (type == MediaType.MOVIE) setOf("movie") else setOf("series", "tv")
        val addons = settingsStore.settings.value.addons.filter { it.enabled && it.url.isNotBlank() }
        val collected = mutableListOf<CatalogItem>()
        for (addon in addons) {
            val manifest = runCatching { cachedManifest(addon) }.getOrNull() ?: continue
            val label = addon.name.ifBlank { manifest.name }
            for (catalog in manifest.catalogs) {
                if (catalog.type.lowercase(Locale.ROOT) !in wantedTypes) continue
                val pageKey = "${type.name}|${addon.url}|${catalog.id}"
                if (pageKey in addonCatalogExhausted) continue
                val skip = addonCatalogSkip.getOrElse(pageKey) { 0 }
                val advertised = catalog.extras.map { it.name }.toSet()
                val supportedExtras = AddonFilters.supported(extras, advertised)
                val channels = runCatching {
                    StremioAddons.fetchCatalog(addon.url, catalog.type, catalog.id, supportedExtras, skip)
                }.getOrDefault(emptyList())
                if (channels.isEmpty()) {
                    addonCatalogExhausted.add(pageKey)
                } else {
                    addonCatalogSkip[pageKey] = skip + channels.size
                    for (channel in channels) {
                        val resolved = resolveAddonRecord(channel.id, type)
                        var item = channel.toCatalogItem(
                            label,
                            type,
                            tmdbId = resolved?.tmdbId,
                            imdbId = if (channel.id.startsWith("tt", ignoreCase = true)) channel.id else null
                        )
                        // Only an addon with no resolved record and no numeric id gets the
                        // title fallback. The fallback id is verified; the addon id is not.
                        val match = if (resolved == null && item.tmdbId <= 0) lookupAddonTitle(item) else null
                        if (match != null) {
                            item = item.copy(tmdbId = match.tmdbId, imdbId = "")
                        }
                        collected += fillAddonMetadata(item, resolved ?: match)
                    }
                }
            }
        }
        return collected.distinctBy { it.key }
    }

    private suspend fun resolveAddonRecord(id: String, type: MediaType): CatalogItem? {
        if (!id.startsWith("tt", ignoreCase = true)) return null
        val cacheKey = "${type.name}|${id.lowercase(Locale.ROOT)}"
        addonRecordCache[cacheKey]?.let { return it }
        val resolved = runCatching { tmdb.findByImdb(id, type) }.getOrNull() ?: return null
        addonRecordCache[cacheKey] = resolved
        return resolved
    }

    /**
     * Fallback for an addon card whose own id gave no TMDB record: match the
     * addon title and year against one TMDB search page. Matches and clean
     * misses are cached for the session so a Playroom refresh asks once.
     */
    private suspend fun lookupAddonTitle(item: CatalogItem): CatalogItem? {
        if (!settingsStore.settings.value.hasTmdbAccess) return null
        val year = item.yearLabel.takeIf { it.length == 4 }
        val cacheKey = "${item.type.name}|${tmdbTitleKey(item.title)}|${year.orEmpty()}"
        addonTitleMatchCache[cacheKey]?.let { return it }
        if (cacheKey in addonTitleMatchMisses) return null
        val match = try {
            tmdb.searchByTitleAndYear(item.title, year, item.type)
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            return null
        }
        if (match == null) {
            addonTitleMatchMisses.add(cacheKey)
            return null
        }
        addonTitleMatchCache[cacheKey] = match
        return match
    }

    /**
     * Fills a bare addon catalog card from TMDB. The IMDb lookup record is used
     * first because it costs no extra request; a numeric TMDB id, or a lookup
     * that still leaves poster or metadata empty, asks for the full detail.
     * When the addon's own numeric id is gone (404/410), the card is matched by
     * title and year instead, so it gets a working id and metadata. The gone id
     * is remembered by TMDB, so a later load skips its detail request.
     */
    private suspend fun fillAddonMetadata(item: CatalogItem, resolved: CatalogItem?): CatalogItem {
        if (!item.needsAddonMetadata()) return item
        if (item.tmdbId <= 0 || !settingsStore.settings.value.hasTmdbAccess) return item
        val filled = resolved?.let { item.fillAddonMetadataFrom(it) } ?: item
        if (!filled.needsAddonMetadata()) return filled
        val cacheKey = "${item.type.name}|${item.tmdbId}"
        var detail = addonMetadataCache[cacheKey]
        // Only the addon's own numeric id can be gone; a resolved record is a
        // TMDB id and never falls back again.
        val gone = resolved == null && tmdb.isUnavailable(item.type, item.tmdbId)
        if (detail == null && !gone) {
            detail = try {
                tmdb.details(item.tmdbId, item.type).also { addonMetadataCache[cacheKey] = it }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                null
            }
        }
        if (detail != null) return filled.fillAddonMetadataFrom(detail)
        if (resolved != null) return filled
        val match = lookupAddonTitle(item) ?: return filled
        return fillAddonMetadata(item.copy(tmdbId = match.tmdbId, imdbId = ""), match)
    }

    suspend fun liveCatalogs(refreshIptv: Boolean = false): LiveCatalogLoad {
        val addons = settingsStore.settings.value.addons.filter { it.enabled && it.url.isNotBlank() }
        val iptvSources = iptvStore.sources.value.filter { it.enabled }
        return coroutineScope {
            val addonResults = addons.map { addon ->
                async(Dispatchers.IO) {
                    val addonLabel = addon.name.ifBlank { addon.url }
                    runCatching { cachedManifest(addon) }
                        .fold(
                            onSuccess = { manifest ->
                                val label = addon.name.ifBlank { manifest.name }
                                manifest.catalogs
                                    .filter { it.type.lowercase(Locale.ROOT) !in NON_LIVE_CATALOG_TYPES }
                                    .map { catalog ->
                                        LiveCatalog(
                                            addonName = label,
                                            addonUrl = addon.url,
                                            id = catalog.id,
                                            name = catalog.name,
                                            type = catalog.type,
                                            extras = catalog.extras
                                        )
                                    } to null
                            },
                            onFailure = { error ->
                                emptyList<LiveCatalog>() to
                                    "$addonLabel: ${error.message ?: "manifest failed"}"
                            }
                        )
                }
            }.awaitAll()
            val iptvResults = iptvSources.map { source ->
                async(Dispatchers.IO) {
                    val failure = if (refreshIptv) {
                        try {
                            refreshIptvSource(source.id)
                            null
                        } catch (c: CancellationException) {
                            throw c
                        } catch (t: Throwable) {
                            "${source.name}: ${t.message ?: "playlist failed"}"
                        }
                    } else {
                        null
                    }
                    val current = iptvStore.source(source.id) ?: source
                    val channels = iptvStore.cachedChannels(current.id).orEmpty()
                    listOf(
                        LiveCatalog(
                            addonName = "IPTV",
                            addonUrl = iptvAddonUrl(current.id),
                            id = current.id,
                            name = current.name,
                            type = "tv",
                            extras = iptvExtras(channels),
                            sourceKind = LiveSourceKind.IPTV,
                            iptvSourceId = current.id
                        )
                    ) to failure
                }
            }.awaitAll()
            LiveCatalogLoad(
                // User-added playlists come first: addon manifests can publish 100+
                // catalogs, which would otherwise bury the IPTV sources at the end.
                catalogs = (iptvResults.flatMap { it.first } + addonResults.flatMap { it.first })
                    .distinctBy { it.key },
                failures = addonResults.mapNotNull { it.second } +
                    iptvResults.mapNotNull { it.second }
            )
        }
    }

    private fun iptvExtras(channels: List<LiveChannel>): List<CatalogExtra> {
        val groups = channels.mapNotNull { it.category?.trim()?.takeIf(String::isNotBlank) }
            .distinct()
            .sorted()
        return if (groups.isEmpty()) emptyList() else listOf(CatalogExtra(name = "group-title", options = groups))
    }

    fun iptvGroups(sourceId: String): List<String> = iptvStore.cachedChannels(sourceId)
        .orEmpty()
        .mapNotNull { it.category?.trim()?.takeIf(String::isNotBlank) }
        .distinct()
        .sorted()

    /**
     * Fetches a user-supplied playlist (or single stream) once so validation is
     * real: the source only lands in storage when at least one channel parsed.
     */
    suspend fun addIptvSource(
        location: String,
        name: String = "",
        epgUrl: String = ""
    ): IptvSource = withContext(Dispatchers.IO) {
        val source = IptvSource(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            location = validateIptvLocation(location),
            epgUrl = epgUrl.trim(),
            addedAt = System.currentTimeMillis()
        )
        fetchAndStoreIptv(source)
    }

    /**
     * Applies edited name, playlist address and guide override. A new address is
     * fetched before anything is stored, so a mistyped URL leaves the working
     * source and its cached channel list in place.
     */
    suspend fun updateIptvSource(
        id: String,
        location: String,
        name: String,
        epgUrl: String
    ): IptvSource = withContext(Dispatchers.IO) {
        val current = iptvStore.source(id) ?: throw IOException("This IPTV source was removed")
        val trimmed = validateIptvLocation(location)
        val updated = current.copy(
            name = name.trim(),
            location = trimmed,
            epgUrl = epgUrl.trim()
        )
        if (trimmed == current.location) {
            iptvStore.put(updated)
            return@withContext updated
        }
        iptvClient.clearGuideCache()
        liveStreams.clear()
        fetchAndStoreIptv(updated)
    }

    suspend fun refreshIptvSource(id: String, force: Boolean = false): IptvSource? = withContext(Dispatchers.IO) {
        val source = iptvStore.source(id) ?: throw IOException("This IPTV source was removed")
        val now = System.currentTimeMillis()
        // Channel selection and app resume call this repeatedly; a full M3U
        // download inside the cooldown reuses the stored channel list. A 429
        // parks the source for its Retry-After window instead of hammering it.
        // An explicit user refresh bypasses the normal window, but not a 429.
        val limitedWaitMs = iptvRefreshPacer.rateLimitedWaitMs(id, now)
        if (limitedWaitMs > 0L) {
            val wait = ((limitedWaitMs + 999L) / 1_000L).coerceAtLeast(1L)
            throw IOException("HTTP 429 · playlist rate-limited; retry in ${wait}s")
        }
        if (!force && iptvRefreshPacer.shouldSkip(id, now, source.lastLoadedAt)) {
            return@withContext source
        }
        try {
            val updated = fetchAndStoreIptv(source)
            iptvRefreshPacer.noteSuccess(id)
            updated
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            val failedAt = System.currentTimeMillis()
            if (t is RateLimitedException) {
                iptvRefreshPacer.noteRateLimited(id, failedAt, t.retryAfterMs)
            } else {
                iptvRefreshPacer.noteFailure(id, failedAt)
            }
            throw t
        }
    }

    private fun validateIptvLocation(location: String): String {
        val trimmed = location.trim()
        if (trimmed.isBlank()) throw IOException("Enter a playlist URL or pick a local file")
        val scheme = trimmed.substringBefore("://", "").lowercase(Locale.US)
        val allowed = setOf("http", "https", "content", "file", "udp", "rtp", "rtsp", "rtmp", "mms")
        if (scheme.isNotEmpty() && scheme !in allowed) {
            throw IOException("Unsupported scheme \"$scheme\": use http(s)://, content://, file://, udp:// or rtp://")
        }
        if (scheme.isEmpty() && !File(trimmed).exists()) {
            throw IOException("Start the address with http(s)://, content://, file://, udp:// or rtp://")
        }
        if (trimmed.startsWith("content://")) {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    Uri.parse(trimmed),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        return trimmed
    }

    fun removeIptvSource(id: String) {
        iptvStore.remove(id)
        iptvClient.clearGuideCache()
        liveStreams.clear()
    }

    /** Clears the in-memory caches (resolved live streams, guide cache, parked
     *  stream URLs) without touching persisted library data or settings. */
    fun clearCaches() {
        iptvClient.clearGuideCache()
        liveStreams.clear()
        SessionUrlMemory.clear()
        playingTodayCache.clear()
    }

    private suspend fun fetchAndStoreIptv(source: IptvSource): IptvSource {
        val playlist = iptvClient.load(source)
        iptvStore.saveChannels(source.id, playlist.channels)
        val stored = source.copy(
            name = source.name.ifBlank {
                playlist.title?.takeIf { it.isNotBlank() } ?: hostLabel(source.cleanLocation)
            },
            kind = playlist.kind,
            extractedEpgUrl = playlist.epgUrl.orEmpty(),
            channelCount = playlist.channels.size,
            lastLoadedAt = System.currentTimeMillis(),
            lastReport = playlist.report?.summary.orEmpty()
        )
        iptvStore.put(stored)
        return stored
    }

    private fun hostLabel(location: String): String = location
        .substringAfter("://")
        .substringBefore('/')
        .substringBefore('?')
        .ifBlank { "IPTV playlist" }

    /** Persists a per-source guide correction and stops automatic detection. */
    fun setIptvEpgShift(id: String, minutes: Int): Boolean {
        val source = iptvStore.source(id) ?: return false
        val clamped = minutes.coerceIn(-12 * 60, 12 * 60)
        if (!source.epgShiftAuto && source.epgShiftMinutes == clamped) return false
        iptvStore.put(source.copy(epgShiftMinutes = clamped, epgShiftAuto = false))
        return true
    }

    /** Hands the source back to detection, discarding any manual correction. */
    fun resetIptvEpgShift(id: String): Boolean {
        val source = iptvStore.source(id) ?: return false
        if (source.epgShiftAuto) return false
        iptvStore.put(source.copy(epgShiftAuto = true))
        return true
    }

    /**
     * Every enabled source's guide is fetched once, corrected (detected or
     * manual) and merged.
     */
    suspend fun iptvEpg(force: Boolean = false): EpgLoad = withContext(Dispatchers.IO) {
        val requests = iptvStore.sources.value
            .filter { it.enabled }
            .mapNotNull { source ->
                val parsed = StreamUrls.parse(source.effectiveEpgUrl.trim())
                parsed.url.takeIf { it.isNotBlank() }
                    ?.let { GuideRequest(source, it, parsed.headers) }
            }
            .distinctBy {
                listOf(it.url, it.headers.toString(), it.source.epgShiftAuto, it.source.epgShiftMinutes)
            }
        if (requests.isEmpty()) return@withContext EpgLoad()
        // Forced refreshes go through loadGuide(force = true), which keeps a
        // short floor and the 429 cooldown. Clearing the cache here would
        // bypass both and re-download the full XMLTV guide on every tap.
        coroutineScope {
            val results = requests.map { request ->
                async(Dispatchers.IO) {
                    val (source, url, headers) = request
                    val startedAt = SystemClock.elapsedRealtime()
                    val result = try {
                        Result.success(
                            withTimeoutOrNull(GUIDE_TIMEOUT_MS) {
                                iptvClient.loadGuide(url, headers, force)
                            }
                        )
                    } catch (c: CancellationException) {
                        throw c
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                    result.fold(
                        onSuccess = { raw ->
                            val elapsed = SystemClock.elapsedRealtime() - startedAt
                            if (raw == null) {
                                Log.w(
                                    "StreamLine:epg",
                                    "${hostLabel(url)} · guide exceeded ${GUIDE_TIMEOUT_MS / 1000}s"
                                )
                                GuideResult(
                                    sourceId = source.id,
                                    failure = "${hostLabel(url)}: guide took longer than ${GUIDE_TIMEOUT_MS / 1000}s"
                                )
                            } else {
                                val parsed = raw.guide
                                val detected = parsed.autoShiftMinutes()
                                val shift = if (source.epgShiftAuto) detected else source.epgShiftMinutes
                                val guide = parsed.shifted(shift)
                                Log.i(
                                    "StreamLine:epg",
                                    "${hostLabel(url)} · ${guide.channelCount} channels · " +
                                        "${guide.programCount} programs · ${elapsed}ms" +
                                        when {
                                            shift == 0 -> ""
                                            source.epgShiftAuto ->
                                                " · auto-shift ${shift}min (declared ${parsed.declaredOffsetMinutes}min)"
                                            else -> " · shifted ${shift}min"
                                        }
                                )
                                GuideResult(
                                    guide = guide,
                                    sourceId = source.id,
                                    autoShift = detected.takeIf { source.epgShiftAuto },
                                    report = raw.report
                                )
                            }
                        },
                        onFailure = {
                            Log.w("StreamLine:epg", "${hostLabel(url)} · ${it.message}")
                            GuideResult(
                                sourceId = source.id,
                                failure = "${hostLabel(url)}: ${it.message ?: "guide failed"}"
                            )
                        }
                    )
                }
            }.awaitAll()
            val merged = EpgGuide.merge(results.mapNotNull { it.guide }, mergedEpgCap)
            // Keep a compact index for the next cold start; the full document
            // is never persisted, only the timestamps NOW/NEXT needs.
            if (!merged.isEmpty) guideIndexStore.save(merged)
            val reports = results.mapNotNull { it.report }
            EpgLoad(
                guide = merged,
                failures = results.mapNotNull { it.failure },
                autoShifts = results.mapNotNull { result ->
                    result.autoShift?.let { result.sourceId to it }
                }.toMap(),
                report = reports.takeIf { it.isNotEmpty() }?.let { list ->
                    PlaylistReport(
                        total = list.sumOf { it.total },
                        skipped = list.sumOf { it.skipped },
                        malformed = list.sumOf { it.malformed }
                    )
                }
            )
        }
    }

    /** Guide restored from disk before the first network refresh completes. */
    fun cachedEpgIndex(): EpgGuide? = guideIndexStore.load()

    private suspend fun cachedManifest(addon: AddonSource): AddonManifest {
        val key = addon.url.trim().trimEnd('/').lowercase()
        addonManifestCache[key]?.let { return it }
        return fetchManifest(addon)
    }

    private suspend fun fetchManifest(addon: AddonSource): AddonManifest {
        val key = addon.url.trim().trimEnd('/').lowercase()
        val manifest = StremioAddons.loadManifest(addon.url)
        addonManifestCache[key] = manifest
        return manifest
    }

    /**
     * Startup addon sync: re-fetches every enabled addon manifest in the background
     * so the Live tab and playback queries use fresh catalogs without a first-tap
     * stall. Runs silently — an offline addon just keeps its previous cache entry.
     */
    suspend fun syncAddonsOnStartup() {
        val addons = settingsStore.settings.value.addons.filter { it.enabled && it.url.isNotBlank() }
        if (addons.isEmpty()) return
        val manifests = coroutineScope {
            addons.map { addon ->
                async(Dispatchers.IO) {
                    runCatching { fetchManifest(addon) }.getOrNull()?.let { addon.id to it }
                }
            }.awaitAll().filterNotNull().toMap()
        }
        if (manifests.isEmpty()) return
        // Provider name and artwork only ever come from the manifest, so the
        // source cards can show the logo the provider publishes.
        settingsStore.update { settings ->
            settings.copy(
                addons = settings.addons.map { addon ->
                    val manifest = manifests[addon.id] ?: return@map addon
                    addon.copy(
                        name = addon.name.ifBlank { manifest.name.trim() },
                        logo = manifest.logo?.takeIf { it.isNotBlank() } ?: addon.logo
                    )
                }
            )
        }
    }

    /** Throws on addon/HTTP failure so the Live tab can show the real reason. */
    suspend fun liveChannels(
        catalog: LiveCatalog,
        extras: Map<String, String> = emptyMap()
    ): List<LiveChannel> = withContext(Dispatchers.IO) {
        if (catalog.sourceKind == LiveSourceKind.IPTV) {
            val id = catalog.iptvSourceId ?: return@withContext emptyList()
            val source = iptvStore.source(id) ?: throw IOException("This IPTV source was removed")
            return@withContext iptvStore.cachedChannels(id) ?: run {
                val loaded = fetchAndStoreIptv(source)
                iptvStore.cachedChannels(loaded.id).orEmpty()
            }
        }
        StremioAddons.fetchCatalog(catalog.addonUrl, catalog.type, catalog.id, extras)
    }

    /**
     * Resolves a live channel to a source the native player can open. Every direct
     * candidate is probed first: live addons keep dead CDN links in their stream
     * list, and an expired HLS token (HTTP 403) otherwise fails after the player
     * has already opened. When only an external watch page exists (DRM/premium
     * feeds) the page is returned so the UI can explain why nothing plays.
     *
     * Addons can publish dozens of dead links, so the probe list is capped and
     * the whole lookup is bounded: tuning must fail into the UI, not leave the
     * player on "Tuning…" while probes queue up.
     */
    suspend fun liveStream(channel: LiveChannel): LiveStreamResult = liveStreams.liveStream(channel)

    /**
     * Warms a neighbouring channel while the OSD is open. Channel surfing is
     * the dominant Live interaction, and without this every zap pays the full
     * addon lookup plus probe round trip. Failures are not cached, so a skipped
     * dead entry can still be retried deliberately.
     */
    suspend fun prefetchLive(channel: LiveChannel) = liveStreams.prefetch(channel)

    /**
     * Addon that published a live channel, for card branding. IPTV lineups are
     * not addons, so they fall back to the generic "Direct" provider.
     */
    private fun liveAddonIdentity(addonUrl: String): Pair<String, String> {
        val target = AddonSource.normalize(addonUrl) ?: return "Direct" to ""
        val addons = settingsStore.settings.value.addons
        val index = addons.indexOfFirst { AddonSource.normalize(it.url) == target }
        val addon = addons.getOrNull(index) ?: return "Direct" to ""
        return addon.name.trim().ifBlank { "Addon ${index + 1}" } to addon.logo.trim()
    }

    private suspend fun resolveLiveStream(channel: LiveChannel): LiveStreamResult =
        withContext(Dispatchers.IO) {
        val userAgent = settingsStore.settings.value.userAgentString
        val playbackEngine = settingsStore.settings.value.playbackEngine
        val (liveProvider, liveProviderLogo) = liveAddonIdentity(channel.addonUrl)
        // IPTV playlist entries already point at the stream; no addon lookup.
        channel.streamUrl?.takeIf { it.isNotBlank() }?.let { raw ->
            val parsed = StreamUrls.parse(raw)
            if (parsed.url.isBlank()) {
                return@withContext LiveStreamResult(error = "empty stream URL")
            }
            val throughMedia3 = parsed.url.startsWith("http://", true) ||
                parsed.url.startsWith("https://", true)
            return@withContext if (throughMedia3) {
                // Short links (jmp2.uk/…) hide the manifest URL; Media3 resolves
                // HLS variants against the URL it is handed, so swap in the target
                // and remember the container the response actually served.
                val resolved = if (StreamUrls.needsKindDiscovery(parsed.url)) {
                    StremioAddons.resolveSource(parsed.url, parsed.headers, userAgent).also {
                        if (it.url != parsed.url) {
                            Log.i("StreamLine:live", "${channel.name} resolved · ${it.url.take(160)}")
                        }
                    }
                } else {
                    SourceResolution(parsed.url, StreamUrls.kindOf(parsed.url))
                }
                LiveStreamResult(
                    option = PlaybackOption(
                        name = channel.name,
                        url = resolved.url,
                        headers = parsed.headers,
                        streamKind = resolved.kind,
                        kindChecked = true
                    )
                )
            } else {
                // udp:// and rtp:// are raw IP transport: libVLC joins the
                // group itself, so they play in-app unless the engine is
                // explicitly External. rtsp/rtmp/mms still need a hand-off.
                if (Multicast.engineFor(parsed.url, playbackEngine) != null) {
                    Log.i("StreamLine:live", "${channel.name} is UDP · VLC route")
                    LiveStreamResult(
                        option = PlaybackOption(
                            name = channel.name,
                            url = parsed.url,
                            headers = parsed.headers
                        )
                    )
                } else {
                    LiveStreamResult(externalUrl = parsed.url, externalOnly = true)
                }
            }
        }
        val streams = try {
            StremioAddons.fetchStreams(channel.addonUrl, channel.type, channel.id)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            return@withContext LiveStreamResult(
                error = t.message ?: "stream lookup failed"
            )
        }
        val external = streams.firstNotNullOfOrNull { it.externalUrl }
        var lastError: String? = null
        var deviceLimited = false
        var denied: PlaybackOption? = null
        val liveOptions = streams.mapNotNull { it.toPlaybackOption(liveProvider, liveProviderLogo) }
        for (option in liveOptions.take(MAX_LIVE_PROBES)) {
            val probe = StremioAddons.probeStream(option.url, option.headers, userAgent)
            if (probe.error == null) {
                var playable = if (probe.url != option.url || probe.kind != null) {
                    option.copy(
                        url = probe.url,
                        streamKind = probe.kind ?: option.streamKind,
                        kindChecked = true
                    )
                } else {
                    option.copy(kindChecked = true)
                }
                // Direct manifests can carry their own protection. Media3 ignores
                // <ms:laurl>/SESSION-KEY, so the DRM session must come from here.
                val manifest = StremioAddons.manifestDrm(probe, option.headers)
                val drm = when {
                    manifest?.drm != null -> manifest.drm
                    manifest?.protected == true -> {
                        lastError = "${manifest.detail ?: "this feed"} is DRM-protected " +
                            "and publishes no licence endpoint"
                        deviceLimited = false
                        Log.i("StreamLine:live", "${channel.name} ${lastError}")
                        continue
                    }
                    else -> option.drm
                }
                if (drm != null && !drm.scheme.supportedOnDevice()) {
                    lastError = "${drm.scheme} DRM is not available on this device"
                    deviceLimited = true
                    Log.i("StreamLine:live", "${channel.name} ${lastError}")
                    continue
                }
                if (drm != null) {
                    playable = playable.copy(drm = drm)
                    Log.i("StreamLine:live", "${channel.name} drm=${drm.scheme} · ${playable.url.take(160)}")
                }
                Log.i("StreamLine:live", "${channel.name} direct · ${playable.url.take(160)}")
                return@withContext LiveStreamResult(option = playable, externalUrl = external)
            }
            // A probe deny is not proof the link is dead: providers answer 403
            // when the probe's own session hits the account limit, 5xx during a
            // transient outage, and one-time tokens can be spent by the probe.
            // Only 404/410 name a gone link, so anything else still reaches the
            // player, whose watchdog and failover handle a real failure.
            if (denied == null && !probe.linkGone) denied = option
            lastError = probe.error
            deviceLimited = false
        }
        // Some addons only publish a watch page. Those pages often inline the
        // direct manifest and, for encrypted feeds, the ClearKey key pair.
        for (pageUrl in streams.mapNotNull { it.externalUrl }.distinct().take(MAX_LIVE_PAGES)) {
            val resolved = try {
                StremioAddons.resolveWatchPage(pageUrl)
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                null
            } ?: continue
            Log.i(
                "StreamLine:live",
                "${channel.name} page · drm=${resolved.drm?.scheme} · ${resolved.url.take(160)}"
            )
            var option = PlaybackOption(
                name = "${channel.name} · ${if (resolved.drm?.scheme == DrmScheme.CLEARKEY) "ClearKey DASH" else "web DASH"}",
                url = resolved.url,
                headers = resolved.headers,
                drm = resolved.drm
            )
            val probe = StremioAddons.probeStream(option.url, option.headers, userAgent)
            if (probe.error == null) {
                val manifest = StremioAddons.manifestDrm(probe, option.headers)
                val pageDrm = option.drm
                val drm = when {
                    // The page handed out the actual ClearKey pair; a DASH
                    // ContentProtection would just re-advertise Widevine.
                    pageDrm?.scheme == DrmScheme.CLEARKEY && !pageDrm.licenseJson.isNullOrBlank() ->
                        pageDrm
                    manifest?.drm != null -> manifest.drm
                    pageDrm != null -> pageDrm
                    manifest?.protected == true -> {
                        lastError = "${manifest.detail ?: "this feed"} is DRM-protected " +
                            "and publishes no licence endpoint"
                        deviceLimited = false
                        Log.i("StreamLine:live", "${channel.name} ${lastError}")
                        continue
                    }
                    else -> null
                }
                if (drm != null && !drm.scheme.supportedOnDevice()) {
                    lastError = "${drm.scheme} DRM is not available on this device"
                    deviceLimited = true
                    Log.i("StreamLine:live", "${channel.name} ${lastError}")
                    continue
                }
                option = if (probe.url != option.url || probe.kind != null) {
                    option.copy(
                        url = probe.url,
                        streamKind = probe.kind ?: option.streamKind,
                        drm = drm,
                        kindChecked = true
                    )
                } else {
                    option.copy(drm = drm, kindChecked = true)
                }
                if (drm != null) Log.i("StreamLine:live", "${channel.name} drm=${drm.scheme} · ${option.url.take(160)}")
                return@withContext LiveStreamResult(option = option, externalUrl = pageUrl)
            }
            if (lastError == null) lastError = probe.error
        }
        denied?.let { option ->
            Log.i("StreamLine:live", "${channel.name} probe denied (${lastError}) · handing to player")
            return@withContext LiveStreamResult(option = option, externalUrl = external)
        }
        when {
            lastError != null -> LiveStreamResult(
                externalUrl = external,
                error = lastError,
                deviceLimited = deviceLimited
            )
            external != null -> LiveStreamResult(externalUrl = external)
            else -> LiveStreamResult(error = "the addon returned no playable links")
        }
    }

    fun installedExternalPlayers(): List<ExternalPlayerInfo> {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse("https://example.com/video.mp4"), "video/*")
        val manager = appContext.packageManager
        val resolved = runCatching {
            manager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrDefault(emptyList())
        val knownOrder = listOf(
            "com.brouken.player", "org.videolan.vlc", "is.xyz.mpv", "com.mxtech.videoplayer.ad",
            "com.mxtech.videoplayer.pro", "com.bsplayer.bspandroid.free", "com.archos.mediacenter.videoplayerfree"
        )
        return resolved.mapNotNull { info ->
            val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
            if (packageName == appContext.packageName) return@mapNotNull null
            val label = runCatching { info.loadLabel(manager).toString() }.getOrDefault(packageName)
            ExternalPlayerInfo(packageName, label)
        }.distinctBy { it.packageName }
            .sortedWith(compareBy(
                { info -> knownOrder.indexOf(info.packageName).let { if (it < 0) Int.MAX_VALUE else it } },
                { it.label.lowercase() }
            ))
    }

    fun openExternally(
        url: String,
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        kind: StreamKind? = null
    ): Boolean {
        val settings = settingsStore.settings.value
        val streamKind = kind ?: StreamUrls.kindOf(url)
        // VLC and mpv ignore the `headers` extra, so a header- or UA-gated
        // origin is handed to the chooser through the loopback relay, which
        // re-sends every request with the addon's pipe headers.
        val gated = headers.isNotEmpty() || settings.playerUserAgent != PlayerUaPreset.DEFAULT
        val relay = if (gated && streamKind != StreamKind.DASH && streamKind != StreamKind.SMOOTH) {
            NativeStreamProxy.proxyStream(url, settings.userAgentString, headers)?.url?.also {
                // The relay is answered by this process; a foreground service
                // keeps Android from freezing it once the other app is in front.
                RelayService.start(appContext)
            }
        } else {
            null
        }
        val launched = ExternalIntents.launchIn(
            context = appContext,
            packageName = null,
            url = relay ?: url,
            referer = referer,
            headers = headers,
            userAgent = settings.userAgentString,
            kind = streamKind
        )
        if (!launched && relay != null) RelayService.stop(appContext)
        return launched
    }

    fun recordProgress(progress: WatchProgress) = libraryStore.saveProgress(progress)

    fun resumeProgress(playbackKey: String): WatchProgress? = libraryStore.progressFor(playbackKey)

    private suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
        val settings = settingsStore.settings.value
        val proxy = settings.proxyBaseUrl.trim().trimEnd('/')
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", Http.BROWSER_USER_AGENT)
            .header("Accept", "application/json,text/html;q=0.9,*/*;q=0.8")
        // Only hand the TMDB key to the configured proxy, never to third-party hosts.
        if (proxy.isNotEmpty() && url.startsWith(proxy, ignoreCase = true) && settings.tmdbApiKey.isNotBlank()) {
            builder.header("X-TMDB-Key", settings.tmdbApiKey.trim())
        }
        val response = Http.client.await(builder.build())
        val code = response.code
        val body = response.bodyStringCapped()
        response.close()
        if (code !in 200..299) {
            val hint = runCatching { JSONObject(body).optString("error") }.getOrNull()
            throw IOException("HTTP $code" + if (!hint.isNullOrBlank()) " · $hint" else "")
        }
        body
    }
}

/**
 * Cache and in-flight sharing for resolved live streams. A tune that lands
 * while a neighbouring prefetch is running awaits that prefetch instead of
 * resolving the channel a second time; if the prefetch is cancelled while the
 * tune is still active, the tune resolves the channel itself.
 */
internal class LiveStreamHub(
    private val resolve: suspend (LiveChannel) -> LiveStreamResult?
) {
    // Resolved channels stay warm for a short window so OSD prefetch and the
    // next tune share one round trip. Provider tokens expire quickly, so a
    // stale entry is dropped and re-resolved instead of handed to the player.
    private val cache = object : LinkedHashMap<String, Pair<Long, LiveStreamResult>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, LiveStreamResult>>?): Boolean =
            size > MAX_CACHED_LIVE_STREAMS
    }
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<LiveStreamResult?>>()

    fun clear() {
        synchronized(cache) { cache.clear() }
    }

    suspend fun liveStream(channel: LiveChannel): LiveStreamResult {
        val key = channel.key
        take(key)?.let { return it }
        // Share an in-flight prefetch for the same channel so a tune that lands
        // while the neighbour prefetch is running does not resolve it twice.
        awaitInFlight(key)?.let { return it }
        // The prefetch may have finished between the first cache check and the
        // await. Check the cache again before resolving the channel here.
        take(key)?.let { return it }
        val result = resolve(channel) ?: LiveStreamResult(error = "stream lookup timed out")
        if (result.option != null) cache(key, result)
        return result
    }

    suspend fun prefetch(channel: LiveChannel) {
        val key = channel.key
        if (key.isBlank()) return
        synchronized(cache) {
            val cached = cache[key]
            if (cached != null && SystemClock.elapsedRealtime() - cached.first <= LIVE_PREFETCH_TTL_MS) return
        }
        val shared = CompletableDeferred<LiveStreamResult?>()
        if (inFlight.putIfAbsent(key, shared) != null) return
        try {
            val result = resolve(channel)
            if (result?.option != null) cache(key, result)
            shared.complete(result)
        } catch (c: CancellationException) {
            shared.cancel(c)
            throw c
        } catch (_: Throwable) {
            // A prefetch is best effort; the real tune reports the failure.
            shared.complete(null)
        } finally {
            inFlight.remove(key, shared)
        }
    }

    /**
     * Waits for an in-flight prefetch of [key] and returns its result. Returns
     * null when no prefetch is running, when it was cancelled (a new tune
     * cancels the old prefetch while this call is still active), or when it
     * failed without a result; the caller then resolves the channel itself.
     */
    private suspend fun awaitInFlight(key: String): LiveStreamResult? {
        val pending = inFlight[key] ?: return null
        return try {
            pending.await()
        } catch (c: CancellationException) {
            if (!currentCoroutineContext().isActive) throw c
            null
        }
    }

    private fun cache(key: String, result: LiveStreamResult) {
        synchronized(cache) { cache[key] = SystemClock.elapsedRealtime() to result }
    }

    private fun take(key: String): LiveStreamResult? {
        if (key.isBlank()) return null
        synchronized(cache) {
            val cached = cache.remove(key) ?: return null
            return if (SystemClock.elapsedRealtime() - cached.first <= LIVE_PREFETCH_TTL_MS) {
                cached.second
            } else {
                null
            }
        }
    }
}
