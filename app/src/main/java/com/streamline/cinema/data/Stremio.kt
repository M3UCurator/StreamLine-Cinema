package com.streamline.cinema.data

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.ByteString.Companion.decodeBase64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Stremio addon protocol: a manifest at `/manifest.json` plus
 * `/stream/{type}/{id}.json` resources that return playable streams.
 */
data class AddonSource(
    val url: String,
    val name: String = "",
    val enabled: Boolean = true,
    /** Provider artwork from the manifest, shown on the source cards. */
    val logo: String = ""
) {
    val id: String get() = url.trim().trimEnd('/').lowercase()

    /** Keeps the path casing; addon hosts are often case-sensitive. */
    val manifestUrl: String
        get() {
            val base = url.trim().trimEnd('/')
            return if (base.endsWith("/manifest.json", ignoreCase = true)) base else "$base/manifest.json"
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("url", url)
        put("name", name)
        put("enabled", enabled)
        put("logo", logo)
    }

    companion object {
        fun fromJson(o: JSONObject) = AddonSource(
            url = o.optString("url"),
            name = o.optString("name"),
            enabled = o.optBoolean("enabled", true),
            logo = o.optString("logo")
        )

        /** Accepts `https://host`, `https://host/` or `https://host/manifest.json`. */
        fun normalize(raw: String): String? {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
            val parsed = trimmed.toHttpUrlOrNull() ?: return null
            val base = parsed.newBuilder().query(null).fragment(null).build().toString().trimEnd('/')
            return if (base.endsWith("/manifest.json")) base else "$base/manifest.json"
        }
    }
}

/**
 * A selection group declared by a catalog (`extra`): `country-name`, `sub-category`,
 * `category`, `search`… Catalogs with options are filtered server-side by the addon.
 */
data class CatalogExtra(
    val name: String,
    val options: List<String> = emptyList(),
    val isRequired: Boolean = false
) {
    /** `skip` is paging, `search` is free text; neither is a chip group. */
    val isSelectable: Boolean get() = options.isNotEmpty() && name != "skip"
}

/** A catalog declared by an addon manifest (live TV/sports addons publish non movie/series types). */
data class AddonCatalog(
    val id: String,
    val name: String,
    val type: String,
    val extras: List<CatalogExtra> = emptyList()
)

data class AddonManifest(
    val id: String,
    val name: String,
    val version: String,
    val description: String?,
    val resources: List<Any>,
    val types: List<String>,
    val idPrefixes: List<String>?,
    val catalogs: List<AddonCatalog> = emptyList(),
    /** Provider artwork declared by the manifest (`logo`). */
    val logo: String? = null
) {
    val supportsStreams: Boolean
        get() = hasResource("stream")

    /** Subtitle-only addons (OpenSubtitles and friends) supply tracks to the player. */
    val supportsSubtitles: Boolean
        get() = hasResource("subtitles")

    /** Catalog-only addons publish browsable lists without streams or subtitles. */
    val supportsCatalogs: Boolean
        get() = catalogs.isNotEmpty()

    private fun hasResource(name: String): Boolean = resources.any { resource ->
        when (resource) {
            is String -> resource == name
            is Map<*, *> -> resource["name"] == name
            else -> false
        }
    }

    companion object {
        fun fromJson(o: JSONObject) = AddonManifest(
            id = o.optString("id"),
            name = o.optString("name", "Addon"),
            version = o.optString("version"),
            description = o.stringOrNull("description"),
            resources = parseResources(o.optJSONArray("resources")),
            types = o.optJSONArray("types").stringList(),
            idPrefixes = o.optJSONArray("idPrefixes")?.stringList()?.takeIf { it.isNotEmpty() },
            catalogs = o.optJSONArray("catalogs")?.let { arr ->
                // Live addons (FayaTV) publish 100+ catalogs; each entry is tiny, so
                // keep room for the whole list instead of truncating it.
                val count = arr.length().coerceAtMost(MAX_CATALOGS)
                (0 until count).mapNotNull { index ->
                    val entry = arr.optJSONObject(index) ?: return@mapNotNull null
                    val id = entry.stringOrNull("id") ?: return@mapNotNull null
                    AddonCatalog(
                        id = id,
                        name = entry.stringOrNull("name") ?: id,
                        type = entry.stringOrNull("type") ?: return@mapNotNull null,
                        extras = parseCatalogExtras(entry)
                    )
                }
            }.orEmpty(),
            logo = o.stringOrNull("logo")?.takeIf {
                it.startsWith("http://") || it.startsWith("https://")
            }
        )

        private fun parseCatalogExtras(entry: JSONObject): List<CatalogExtra> {
            val extras = LinkedHashMap<String, CatalogExtra>()
            entry.optJSONArray("extra")?.let { arr ->
                for (index in 0 until arr.length()) {
                    val o = arr.optJSONObject(index) ?: continue
                    val name = o.stringOrNull("name") ?: continue
                    extras[name] = CatalogExtra(
                        name = name,
                        options = o.optJSONArray("options").optionList(),
                        isRequired = o.optBoolean("isRequired", false)
                    )
                }
            }
            // Older manifests declare extras as name arrays instead of descriptor objects.
            val required = entry.optJSONArray("extraRequired")?.stringList()?.toSet().orEmpty()
            entry.optJSONArray("extraSupported")?.stringList().orEmpty().forEach { name ->
                extras.putIfAbsent(name, CatalogExtra(name = name, isRequired = name in required))
            }
            return extras.values.toList()
        }

        private fun parseResources(arr: JSONArray?): List<Any> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).mapNotNull { index ->
                when (val value = arr.opt(index)) {
                    is String -> value
                    is JSONObject -> value.asMap()
                    else -> null
                }
            }
        }
    }
}

/** Subtitle entry from a stream's inline `subtitles` array or `/subtitles/…` resource. */
data class AddonSubtitle(
    val url: String,
    val lang: String = "",
    val label: String? = null,
    /** Request headers kept out of the subtitle URI and read via SubtitleUriRegistry. */
    val headers: Map<String, String> = emptyMap()
) {
    companion object {
        fun fromJson(o: JSONObject): AddonSubtitle? {
            val url = o.stringOrNull("url")?.takeIf { it.startsWith("http") } ?: return null
            val lang = o.stringOrNull("lang")
                ?: o.optJSONArray("langs")?.stringList()?.firstOrNull()
                ?: ""
            return AddonSubtitle(
                url = url,
                lang = lang,
                // OpenSubtitles labels a track by its file, not by `label`.
                label = o.stringOrNull("label") ?: o.stringOrNull("subtitleFileName")
            )
        }
    }
}

/** A season plus the episode span a source claims, e.g. `S02E05` or `S02E05-E06`. */
data class EpisodeLabel(val season: Int, val episodes: IntRange) {
    fun covers(season: Int, episode: Int): Boolean =
        this.season == season && episode in episodes
}

data class StreamItem(
    val name: String?,
    val title: String?,
    val url: String?,
    val externalUrl: String?,
    val behaviorHints: Map<String, Any>?,
    val subtitles: List<AddonSubtitle> = emptyList()
) {
    /**
     * Season/episode this source advertises in its own label. Used only to reject
     * a source that names a different episode; an unlabelled source is not
     * assumed to be wrong.
     */
    fun advertisedEpisodes(): EpisodeLabel? {
        val text = labelText()
        for (pattern in EPISODE_RANGE_PATTERNS) {
            val match = pattern.find(text) ?: continue
            val season = match.groupValues[1].toIntOrNull() ?: continue
            val first = match.groupValues[2].toIntOrNull() ?: continue
            val last = match.groupValues[3].toIntOrNull() ?: first
            if (first > last) continue
            return EpisodeLabel(season, first..last)
        }
        for (pattern in EPISODE_PATTERNS) {
            val match = pattern.find(text) ?: continue
            val season = match.groupValues[1].toIntOrNull() ?: continue
            val episode = match.groupValues[2].toIntOrNull() ?: continue
            // "16x9" / "21x9" are aspect ratios, not season 16 episode 9.
            if (pattern === ASPECT_LIKE_PATTERN && (season to episode) in ASPECT_PAIRS) continue
            return EpisodeLabel(season, episode..episode)
        }
        return null
    }

    fun advertisedEpisode(): Pair<Int, Int>? =
        advertisedEpisodes()?.let { it.season to it.episodes.first }

    /** Season named without an episode, e.g. a `Season 2 Complete` pack. */
    fun advertisedSeason(): Int? {
        val text = labelText()
        // A loose episode marker means this is an episode label we could not
        // parse; claiming it is a season pack would let it pass for any episode.
        if (UNPARSED_EPISODE.containsMatchIn(text)) return null
        return SEASON_PATTERN.find(text)?.groupValues?.get(1)?.toIntOrNull()
    }

    /** An episode-sized token we cannot place, so the label cannot be trusted. */
    fun hasUnparsedEpisodeMarker(): Boolean =
        advertisedEpisodes() == null && UNPARSED_EPISODE.containsMatchIn(labelText())

    private fun labelText(): String = listOfNotNull(name, title).joinToString(" ")

    /** Behaviour hints can carry CDN request headers (`proxyHeaders.request`). */
    fun requestHeaders(): Map<String, String> {
        val proxy = behaviorHints?.get("proxyHeaders") as? Map<*, *> ?: return emptyMap()
        val request = proxy["request"] as? Map<*, *> ?: return emptyMap()
        return request.entries.mapNotNull { (key, value) ->
            val name = key as? String ?: return@mapNotNull null
            val text = when (value) {
                is String -> value
                is Map<*, *> -> value["value"] as? String
                else -> null
            } ?: return@mapNotNull null
            name to text
        }.toMap()
    }

    /**
     * Size from `behaviorHints.videoSize` (bytes) as a card label. Addons that
     * publish it often leave the size out of `name`/`title`, so this is the only
     * input the file-size cap can use for them.
     */
    fun hintSize(): String {
        val bytes = when (val raw = behaviorHints?.get("videoSize")) {
            is Number -> raw.toLong()
            is String -> raw.toLongOrNull()
            else -> null
        } ?: return ""
        if (bytes <= 0L) return ""
        return if (bytes >= 1_000_000_000L) {
            String.format(Locale.US, "%.1f GB", bytes / 1_000_000_000.0)
        } else {
            String.format(Locale.US, "%.0f MB", bytes / 1_000_000.0)
        }
    }

    companion object {
        private val EPISODE_RANGE_PATTERNS = listOf(
            // S01E01-E02, S01E01-02, S01E01~E02 and S01E01E02.
            Regex("""\bS(\d{1,2})\s*[._ -]?\s*E(\d{1,3})\s*(?:E|[-~–])\s*(?:S\d{1,2}\s*[._ -]?\s*)?E?(\d{1,3})\b""", RegexOption.IGNORE_CASE)
        )
        private val EPISODE_PATTERNS = listOf(
            Regex("""\bS(\d{1,2})\s*[._ -]?\s*E(\d{1,3})\b""", RegexOption.IGNORE_CASE),
            Regex("""\bSeason\s*(\d{1,2})\s*(?:[·,/–-]\s*)?Ep(?:isode)?\.?\s*(\d{1,3})\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(\d{1,2})x(\d{1,3})\b""")
        )
        private val ASPECT_LIKE_PATTERN = EPISODE_PATTERNS[2]
        private val ASPECT_PAIRS = setOf(16 to 9, 16 to 10, 21 to 9, 4 to 3)
        private val SEASON_PATTERN = Regex("""\bSeason\s*(\d{1,2})\b""", RegexOption.IGNORE_CASE)
        private val UNPARSED_EPISODE = Regex("""\b(?:Ep|Episode)\.?\s*\d{1,3}\b""", RegexOption.IGNORE_CASE)

        /**
         * Where the first season/episode or season-pack marker starts in [label].
         * Everything before it is what the label claims as the show, so callers
         * that compare show names can stop reading at this index.
         */
        fun episodeMarkerStart(label: String): Int? {
            val matches = (EPISODE_RANGE_PATTERNS + EPISODE_PATTERNS + listOf(SEASON_PATTERN))
                .mapNotNull { pattern ->
                    pattern.find(label)?.takeUnless {
                        pattern === ASPECT_LIKE_PATTERN &&
                            (it.groupValues[1].toIntOrNull() to it.groupValues[2].toIntOrNull()) in ASPECT_PAIRS
                    }
                }
            return matches.minByOrNull { it.range.first }?.range?.first
        }

        fun fromJson(o: JSONObject) = StreamItem(
            name = o.stringOrNull("name"),
            title = o.stringOrNull("title"),
            url = o.stringOrNull("url")?.takeIf { it.startsWith("http") },
            externalUrl = o.stringOrNull("externalUrl")?.takeIf { it.startsWith("http") },
            behaviorHints = o.optJSONObject("behaviorHints")?.asMap(),
            subtitles = o.optJSONArray("subtitles")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { AddonSubtitle.fromJson(it) }
                }
            }.orEmpty()
        )
    }
}

/** A watch page scraped down to a direct manifest, plus any DRM keys it published. */
data class ResolvedWatchStream(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val drm: DrmConfig? = null
)

/**
 * Protection advertised by a manifest itself. Media3 ignores `<ms:laurl>` and
 * HLS `SESSION-KEY` licence endpoints, so the DRM session has to be built from
 * what is parsed here. [protected] is set even when [drm] is null, which means
 * the feed is encrypted but advertises no usable licence (FairPlay, or a
 * PlayReady/Widevine server the device cannot reach).
 */
data class ManifestDrm(
    val protected: Boolean,
    val drm: DrmConfig? = null,
    val detail: String? = null
)

data class StreamResponse(val streams: List<StreamItem>) {
    companion object {
        fun fromJson(o: JSONObject) = StreamResponse(
            streams = o.optJSONArray("streams")?.let { arr ->
                val count = arr.length().coerceAtMost(64)
                (0 until count).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { StreamItem.fromJson(it) }
                }
            }.orEmpty()
        )
    }
}

enum class LiveSourceKind { ADDON, IPTV }

/** Live catalog owned by an addon: FayaTV-style feeds expose `tv`/`sports` types. */
data class LiveCatalog(
    val addonName: String,
    val addonUrl: String,
    val id: String,
    val name: String,
    val type: String,
    val extras: List<CatalogExtra> = emptyList(),
    val sourceKind: LiveSourceKind = LiveSourceKind.ADDON,
    val iptvSourceId: String? = null
) {
    val key: String
        get() = if (iptvSourceId != null) "iptv|$iptvSourceId" else "$addonUrl|$type|$id"

    /** Groups the user can filter this catalog by (country, category, sub-category…). */
    val selectableExtras: List<CatalogExtra> get() = extras.filter { it.isSelectable }
}

/** Catalogs that loaded plus one readable line per addon whose manifest failed. */
data class LiveCatalogLoad(
    val catalogs: List<LiveCatalog>,
    val failures: List<String> = emptyList()
)

/**
 * Channel entry from a live catalog's `metas` array, or one line of an IPTV
 * playlist. [streamUrl] is set for IPTV entries and may carry the
 * `url|Header=value` pipe syntax; addon channels keep it null and resolve
 * through `/stream`.
 */
data class LiveChannel(
    val id: String,
    val name: String,
    val type: String,
    val addonUrl: String,
    val poster: String? = null,
    val description: String? = null,
    val releaseInfo: String? = null,
    val category: String? = null,
    val streamUrl: String? = null,
    val epgId: String? = null,
    val channelNumber: Int? = null,
    val sourceId: String? = null
) {
    val key: String get() = "$addonUrl|$id"

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("type", type)
        put("addonUrl", addonUrl)
        put("poster", poster ?: JSONObject.NULL)
        put("description", description ?: JSONObject.NULL)
        put("releaseInfo", releaseInfo ?: JSONObject.NULL)
        put("category", category ?: JSONObject.NULL)
        put("streamUrl", streamUrl ?: JSONObject.NULL)
        put("epgId", epgId ?: JSONObject.NULL)
        put("channelNumber", channelNumber ?: JSONObject.NULL)
        put("sourceId", sourceId ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(o: JSONObject) = LiveChannel(
            id = o.optString("id"),
            name = o.optString("name"),
            type = o.optString("type"),
            addonUrl = o.optString("addonUrl"),
            poster = o.stringOrNull("poster"),
            description = o.stringOrNull("description"),
            releaseInfo = o.stringOrNull("releaseInfo"),
            category = o.stringOrNull("category"),
            streamUrl = o.stringOrNull("streamUrl"),
            epgId = o.stringOrNull("epgId"),
            channelNumber = o.optInt("channelNumber").takeIf { it > 0 },
            sourceId = o.stringOrNull("sourceId")
        )
    }
}

/** Converts a live catalog entry into a browsable movie or series item. */
fun LiveChannel.toCatalogItem(
    addonName: String,
    type: MediaType,
    tmdbId: Int? = null,
    imdbId: String? = null
): CatalogItem {
    val resolvedTmdbId = tmdbId ?: id.toIntOrNull() ?: run {
        val hash = (id + "|" + addonUrl).hashCode()
        val base = if (hash == Int.MIN_VALUE) 1 else kotlin.math.abs(hash)
        -(base + 1_000_000)
    }
    val resolvedImdbId = imdbId ?: if (id.startsWith("tt", ignoreCase = true)) id else ""
    return CatalogItem(
        tmdbId = resolvedTmdbId,
        type = type,
        title = name,
        year = releaseInfo?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) },
        overview = description.orEmpty(),
        posterUrl = poster,
        imdbId = resolvedImdbId,
        source = addonName
    )
}

/** True when an addon catalog card lacks a poster or basic metadata. */
fun CatalogItem.needsAddonMetadata(): Boolean =
    posterUrl.isNullOrBlank() || overview.isBlank() || rating == null ||
        yearLabel.isBlank() || genres.isEmpty()

/**
 * Fills the fields an addon catalog entry left empty with values from the TMDB
 * record for the same title. Values the addon already supplied, plus its source
 * and stream data, stay in place.
 */
fun CatalogItem.fillAddonMetadataFrom(tmdb: CatalogItem): CatalogItem = copy(
    title = title.ifBlank { tmdb.title },
    year = year?.takeIf { it.isNotBlank() } ?: tmdb.year,
    releaseDate = releaseDate?.takeIf { it.isNotBlank() } ?: tmdb.releaseDate,
    overview = overview.ifBlank { tmdb.overview },
    tagline = tagline.ifBlank { tmdb.tagline },
    posterUrl = posterUrl?.takeIf { it.isNotBlank() } ?: tmdb.posterUrl,
    backdropUrl = backdropUrl?.takeIf { it.isNotBlank() } ?: tmdb.backdropUrl,
    imdbId = imdbId.ifBlank { tmdb.imdbId },
    rating = rating ?: tmdb.rating,
    voteCount = voteCount ?: tmdb.voteCount,
    certification = certification ?: tmdb.certification,
    originalLanguage = originalLanguage.ifBlank { tmdb.originalLanguage },
    originCountries = originCountries.ifEmpty { tmdb.originCountries },
    genres = genres.ifEmpty { tmdb.genres },
    runtimeMinutes = runtimeMinutes ?: tmdb.runtimeMinutes,
    logoUrl = logoUrl?.takeIf { it.isNotBlank() } ?: tmdb.logoUrl,
    cast = cast.ifEmpty { tmdb.cast },
    director = director.ifBlank { tmdb.director },
    seasons = seasons.ifEmpty { tmdb.seasons }
)

/**
 * Outcome of a live channel lookup: a probed playable source, the addon's external
 * watch page (DRM/premium feeds), or a readable failure reason.
 */
data class LiveStreamResult(
    val option: PlaybackOption? = null,
    val externalUrl: String? = null,
    val error: String? = null,
    /**
     * A source with no in-app route: rtsp/rtmp/mms feeds, or udp/rtp while the
     * engine is set to External. UDP/RTP otherwise plays in-app on libVLC.
     */
    val externalOnly: Boolean = false,
    /**
     * The feed is fine but this device has no MediaDrm module for its scheme, so
     * it must not count against the channel's link health.
     */
    val deviceLimited: Boolean = false
)

/**
 * Result of a liveness probe. [url] is the final absolute URL after redirects
 * (the original when the chain could not be walked); [error] is null when the
 * link looks playable.
 */
data class StreamProbe(
    val url: String,
    val error: String? = null,
    val status: Int? = null,
    /** Manifest body when the probe fetched one; DRM detection reuses it. */
    val manifest: String? = null,
    /** HLS/DASH/Smooth detected from the redirect target or its Content-Type. */
    val kind: StreamKind? = null,
    /** True when a 2xx response was inspected, even if [kind] stayed null. */
    val kindChecked: Boolean = false
) {
    val playable: Boolean get() = error == null

    /** 404/410 name a link that is gone; every other failure may be the probe's own session. */
    val linkGone: Boolean get() = status == 404 || status == 410
}

/**
 * Where a source really points after its redirect chain, and what it serves.
 * [kind] is null when neither the final path nor the response identifies the
 * container (a plain progressive file, or an endpoint that hides everything).
 */
data class SourceResolution(
    val url: String,
    val kind: StreamKind? = null,
    val contentType: String? = null
)

/**
 * Addon stream as a playable source. Entries that only carry `externalUrl`
 * (upsell pages, configuration links) are not playable and return null.
 */
internal fun StreamItem.toPlaybackOption(label: String, logo: String = ""): PlaybackOption? {
    val rawUrl = url?.takeIf { it.isNotBlank() } ?: return null
    // `url|User-Agent=…&Referer=…` keeps short-lived tokens out of the manifest.
    val parsed = StreamUrls.parse(rawUrl)
    if (parsed.url.isBlank()) return null
    val meta = StreamPresentation.parse(label, name, title, logo)
        .let { card ->
            if (card.size.isNotBlank()) card else card.copy(size = hintSize())
        }
    // Some addons leave `name` empty and describe the quality in `title`.
    val detail = name?.trim()?.takeIf { it.isNotEmpty() }
        ?: title?.trim()?.takeIf { it.isNotEmpty() }?.take(48)
    val displayName = when {
        meta.headline.isNotBlank() && meta.subhead.isNotBlank() ->
            "$label · ${meta.headline} ${meta.subhead}"
        meta.headline.isNotBlank() -> "$label · ${meta.headline}"
        detail == null -> label
        else -> "$label · $detail"
    }.take(72)
    return PlaybackOption(
        name = displayName,
        url = parsed.url,
        headers = StreamUrls.mergeHeaders(requestHeaders(), parsed.headers),
        streamKind = StreamUrls.kindOf(parsed.url),
        subtitles = subtitles,
        meta = meta
    )
}

object StremioAddons {

    /**
     * Subtitle source used when the viewer has not added one: OpenSubtitles v3
     * answers `/subtitles/{type}/{id}.json` like any other Stremio addon, so the
     * captions toggle can offer English tracks on a fresh install.
     */
    const val DEFAULT_SUBTITLE_ADDON = "https://opensubtitles-v3.strem.io/manifest.json"

    /**
     * Configured subtitle addon URLs plus the built-in default, de-duplicated
     * so a viewer who already added OpenSubtitles does not fetch it twice.
     */
    fun subtitleSources(configured: List<String>): List<String> =
        (configured + DEFAULT_SUBTITLE_ADDON)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.trimEnd('/').lowercase() }

    /** Probes pull tiny playlist bodies; they must never hang the Live tab. */
    private val probeClient: OkHttpClient by lazy {
        Http.client.newBuilder()
            .callTimeout(10, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    /** `tmdb:123` for movies, `tmdb:123:2:5` for series episodes; blank without an episode. */
    fun contentId(item: CatalogItem, season: Int?, episode: Int?): String =
        if (item.isSeries) {
            if (item.tmdbId <= 0 || season == null || episode == null) "" else "tmdb:${item.tmdbId}:$season:$episode"
        } else {
            if (item.tmdbId <= 0) "" else "tmdb:${item.tmdbId}"
        }

    /**
     * Ids to query, best match first: the TMDB id is the identity every metadata
     * record was resolved from, so it leads; the `tt…` id that TMDB translates for
     * the same record follows for addons that only accept `idPrefixes: ["tt"]`.
     *
     * A series without an explicit episode has no single correct stream id, so the
     * list is empty instead of defaulting to S1E1 — that guess used to search a
     * different episode than the one the viewer was watching.
     */
    fun contentIds(item: CatalogItem, season: Int?, episode: Int?): List<String> {
        if (item.tmdbId <= 0) return emptyList()
        val suffix = if (item.isSeries) {
            if (season == null || episode == null || season < 0 || episode < 1) return emptyList()
            ":$season:$episode"
        } else ""
        val imdb = item.imdbId.trim().lowercase()
            .takeIf { IMDB_ID.matches(it) }
            ?.plus(suffix)
        return listOfNotNull("tmdb:${item.tmdbId}$suffix", imdb).distinct()
    }

    private val IMDB_ID = Regex("^tt\\d{6,10}$")

    fun isImdbId(value: String): Boolean = IMDB_ID.matches(value.trim().lowercase())

    /**
     * Offline fallback only: TMDB normally translates the id at search time, but
     * when it cannot be reached the id TMDB itself supplied for the record
     * (`tmdbLoaded` + `source == "TMDB"`) may still be used. Ids scraped from list
     * markup, or attached to an item we never resolved, never qualify.
     */
    fun canQueryStoredImdb(imdbId: String, tmdbLoaded: Boolean, source: String): Boolean =
        tmdbLoaded && source == "TMDB" && isImdbId(imdbId)

    /**
     * A source that names a different season/episode than the one requested is
     * another episode (or another title entirely) and must never play. Unlabelled
     * sources pass, since most addons publish only a quality label.
     */
    fun streamMatchesRequest(
        stream: StreamItem,
        isSeries: Boolean,
        season: Int?,
        episode: Int?
    ): Boolean {
        // A token that looks like an episode but did not parse cannot be cleared.
        if (stream.hasUnparsedEpisodeMarker()) return false
        val labelled = stream.advertisedEpisodes()
        if (labelled != null) {
            if (!isSeries || season == null || episode == null) return false
            return labelled.covers(season, episode)
        }
        val labelledSeason = stream.advertisedSeason() ?: return true
        return isSeries && season != null && labelledSeason == season
    }

    /**
     * True when the source's own text names a different film than [title].
     *
     * Addons answer an id with whatever their indexer matched, and a similarly
     * named neighbour can win: "Heart of the Beast (2026)" was served for
     * "The Beast (2026)" and played because only episodes were checked. A label
     * counts as a title claim only when it states one next to a release year in
     * the same script; quality-only, group-only and unreadable labels pass
     * because they make no claim either way. Alternate titles split by `/` or
     * `|` are honoured — one matching segment clears the whole stream.
     */
    fun streamNamesAnotherTitle(stream: StreamItem, title: String): Boolean {
        val expected = titleWords(title) ?: return false
        var mismatched = false
        for (text in stream.titleTexts()) {
            for (segment in TITLE_SEGMENTS.split(text)) {
                val claim = titleClaim(segment) ?: continue
                if (claim.matches(expected)) return false
                if (claim.namesAnother(expected)) mismatched = true
            }
        }
        return mismatched
    }

    /**
     * True when a series source's own text names a different show than [title].
     *
     * A series label carries the show before its season/episode marker and the
     * episode title after it: `The.Office.US.S03E04.The.Coup.1080p` claims "The
     * Office US" and nothing from `S03E04` on is read. Segments before the
     * marker are alternate-title claims as well, so `Show - S03E04` and
     * `Show - The Coup - S03E04` both claim "Show". Region tags, release words
     * and a year sit in these labels without naming a different show, and a
     * label with no marker makes no claim at all.
     */
    fun streamNamesAnotherShow(stream: StreamItem, title: String): Boolean {
        val expected = titleWords(title) ?: return false
        var mismatched = false
        for (text in stream.titleTexts()) {
            val cleaned = DOMAIN.replace(URL_TEXT.replace(text, " "), " ")
            for (claim in showClaims(cleaned)) {
                if (claim.matchesShow(expected)) return false
                if (claim.namesAnotherShow(expected)) mismatched = true
            }
        }
        return mismatched
    }

    /** What the words before the first season/episode marker claim as the show. */
    private fun showClaims(text: String): List<List<String>> {
        val segments = TITLE_SEGMENTS.split(text)
        val marked = segments.indexOfFirst { StreamItem.episodeMarkerStart(it) != null }
        if (marked < 0) return emptyList()
        return segments.subList(0, marked + 1).mapNotNull { segment ->
            val cut = StreamItem.episodeMarkerStart(segment) ?: segment.length
            titleWords(segment.substring(0, cut))
        }
    }

    private fun List<String>.matchesShow(expected: List<String>): Boolean {
        if (isEmpty() || expected.isEmpty()) return false
        if (this == expected) return true
        val start = indexOfSlice(expected)
        if (start < 0) return false
        val before = subList(0, start)
        val after = subList(start + expected.size, size)
        return before.all { it in SHOW_NOISE } &&
            after.all { it in SHOW_NOISE || YEAR_WORD.matches(it) }
    }

    /**
     * A claim of two or more readable words, in the requested title's script,
     * that is not the requested title. Region tags, release words and a year
     * are label furniture rather than words of a show name.
     */
    private fun List<String>.namesAnotherShow(expected: List<String>): Boolean {
        val meaningful = filterNot { it in SHOW_NOISE || YEAR_WORD.matches(it) }
        return meaningful.size >= 2 && scriptOf(meaningful) == scriptOf(expected)
    }

    /** The text a source publishes about itself: tag lines, release line, filename. */
    private fun StreamItem.titleTexts(): List<String> = listOfNotNull(
        name,
        title,
        behaviorHints?.get("filename") as? String
    ).filter { it.isNotBlank() }

    /** A release line split into title claims: alternate titles and tag groups. */
    private val TITLE_SEGMENTS = Regex("""[\r\n|/]+|\s+[-–—]\s+""")

    /**
     * Where a release name stops being a title: the release year or the first
     * quality/source/codec/audio/channel token. Matching only the segment before
     * it keeps `Fight.Club.1999.1080p.WEB-DL` from being read as one long title.
     */
    private val TITLE_CUT = Regex(
        """(?i)\b(?:(?:19|20)\d{2}|8k|4320p|4k|2160p|1440p|1080p|720p|576p|480p|""" +
            """360p|240p|sd|uhd|remux|blu[\s._-]?ray|bdremux|bdrip|web[\s._-]?dl|webdl|""" +
            """web[\s._-]?rip|webrip|hdtv|dvd[\s._-]?rip|hdcam|web|hevc|h[\s._-]?265|""" +
            """x265|avc|h[\s._-]?264|x264|av1|vp9|hdr10\+|hdr10|hdr|dolby\s*vision|dovi|""" +
            """dv|hlg|sdr|atmos|truehd|ddp|dd\+|e-?ac-?3|ac-?3|dts|flac|aac|opus|multi""" +
            """(?:sub|-sub)?|vostfr|truefrench|vff|vfq|vf2|vf|vo|vost|dual)\b"""
    )
    private val YEAR_WORD = Regex("""(?:19|20)\d{2}""")

    /** Domains and URLs prefix release names on some indexers and clarify nothing. */
    private val URL_TEXT = Regex("""(?i)https?://\S+""")
    private val DOMAIN = Regex(
        """(?i)\b(?:www\.)?[\w-]+(?:\.[\w-]+)*\.(?:com|net|org|to|cc|me|io|tv|xyz|info|""" +
            """mx|am|la|ws|is|si|re|su|pm|ch|li|nl|se|nu|ag|lt|cd|ac|uk|in)\b"""
    )

    /**
     * Group, indexer and language words that may sit beside a title without
     * being part of it: `YTS MX The Beast 2026`, `French The Beast 2026`.
     * Articles are here because a title keeps its meaning without them.
     */
    private val TITLE_NOISE = setOf(
        "the", "a", "an", "www", "http", "https", "com", "net", "org", "to", "cc",
        "me", "io", "tv", "xyz", "info", "mx", "am", "la", "ws", "is", "si", "re",
        "su", "pm", "ch", "li", "nl", "se", "nu", "ag", "lt", "cd", "ac", "uk", "in",
        "yts", "yify", "rarbg", "eztv", "ettv", "torrentio", "stremio",
        "torrent", "download", "magnet", "sub", "subs", "subbed", "dubbed",
        "hindi", "tamil", "telugu", "malayalam", "kannada", "english",
        "french", "spanish", "german", "italian", "japanese", "korean", "russian"
    )

    /**
     * Region tags that separate same-name remakes but name no show themselves,
     * so `The.Office.US.S01E01` is not a different show from "The Office".
     */
    private val REGION_MARKERS = setOf("us", "usa", "gb", "uk", "au", "ca", "nz", "ie", "eu", "latam")

    /** Series labels also carry edition and collection words around the name. */
    private val SHOW_NOISE = TITLE_NOISE + REGION_MARKERS + setOf(
        "complete", "proper", "repack", "extended", "uncut", "remastered",
        "restored", "series", "collection", "anthology", "edition", "limited", "mini"
    )
    private val LEADING_ARTICLES = setOf("the", "a", "an")
    private val LETTER_OR_DIGIT = Regex("""[\p{L}\p{N}]+""")
    private val COMBINING_MARKS = Regex("""\p{M}+""")

    private enum class Script { LATIN, OTHER, MIXED }

    /** What one release line says about the title, before and with its year. */
    private data class TitleClaim(
        val head: List<String>,
        val throughYear: List<String>,
        val hasYear: Boolean
    ) {
        fun matches(expected: List<String>): Boolean =
            head.matchesTitle(expected) || (hasYear && throughYear.matchesTitle(expected))

        /**
         * A claim this matcher could not place: it has a year and at least two
         * words written in the requested title's script, and those words are
         * not the requested title, so it names another release.
         */
        fun namesAnother(expected: List<String>): Boolean =
            hasYear && head.size >= 2 && scriptOf(head) == scriptOf(expected)
    }

    /**
     * The expected title appears in [words], possibly with group/indexer words
     * and articles around it. `YTS The Beast` clears; `Heart of the Beast`
     * does not, because `heart` and `of` are not noise.
     */
    private fun List<String>.matchesTitle(expected: List<String>): Boolean {
        if (isEmpty() || expected.isEmpty()) return false
        if (this == expected) return true
        val start = indexOfSlice(expected)
        if (start < 0) return false
        val before = subList(0, start)
        val after = subList(start + expected.size, size)
        return before.all { it in TITLE_NOISE } && after.all { it in TITLE_NOISE }
    }

    private fun List<String>.indexOfSlice(slice: List<String>): Int {
        if (slice.size > size) return -1
        for (start in 0..(size - slice.size)) {
            if (subList(start, start + slice.size) == slice) return start
        }
        return -1
    }

    /** Normalised words of a title, without the leading article. */
    private fun titleWords(text: String): List<String>? {
        val folded = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .replace("&", " and ")
            .replace("'", "")
            .replace("’", "")
            .lowercase(Locale.US)
        val words = LETTER_OR_DIGIT.findAll(folded).map { it.value }.toList()
        return words.dropWhile { it in LEADING_ARTICLES }.takeIf { it.isNotEmpty() }
    }

    private fun titleClaim(segment: String): TitleClaim? {
        val cleaned = DOMAIN.replace(URL_TEXT.replace(segment, " "), " ")
        val cut = TITLE_CUT.find(cleaned)
        val head = titleWords(cleaned.substring(0, cut?.range?.first ?: cleaned.length))
            ?: return null
        val year = cut?.value?.takeIf { YEAR_WORD.matches(it) } ?: return TitleClaim(head, head, false)
        return TitleClaim(head, head + year, true)
    }

    private fun scriptOf(words: List<String>): Script {
        var latin = false
        var other = false
        for (word in words) {
            for (ch in word) {
                if (ch in 'a'..'z') latin = true else if (ch.isLetter()) other = true
            }
        }
        return when {
            latin && other -> Script.MIXED
            latin -> Script.LATIN
            else -> Script.OTHER
        }
    }

    suspend fun loadManifest(baseUrl: String): AddonManifest {
        val url = AddonSource.normalize(baseUrl)
            ?: throw IOException("Enter an addon base URL starting with http:// or https://")
        return AddonManifest.fromJson(JSONObject(getText(url, MAX_MANIFEST_BYTES)))
    }

    suspend fun fetchStreams(baseUrl: String, type: String, id: String): List<StreamItem> {
        val url = resourceUrl(baseUrl, "stream", type, id) ?: return emptyList()
        return StreamResponse.fromJson(JSONObject(getText(url, MAX_RESOURCE_BYTES))).streams
    }

    /**
     * Some live addons publish only an external watch page. Those pages usually
     * inline the direct DASH/HLS manifest and, for encrypted feeds, the ClearKey
     * `kid`/`key` pair. Resolve once and cache briefly so channel zapping does
     * not re-download the page every time.
     */
    suspend fun resolveWatchPage(pageUrl: String): ResolvedWatchStream? = withContext(Dispatchers.IO) {
        val now = SystemClock.elapsedRealtime()
        synchronized(watchPageCache) {
            watchPageCache[pageUrl]?.takeIf { now - it.second < WATCH_PAGE_TTL_MS }?.let { return@withContext it.first }
        }
        val html = runCatching { getText(pageUrl, MAX_WATCH_PAGE_BYTES, accept = "text/html,application/xhtml+xml,*/*") }
            .getOrNull()
        val resolved = html?.let { parseWatchPage(it, pageUrl) }
        synchronized(watchPageCache) {
            if (watchPageCache.size > 32) watchPageCache.clear()
            watchPageCache[pageUrl] = resolved to now
        }
        resolved
    }

    internal fun parseWatchPage(html: String, pageUrl: String): ResolvedWatchStream? {
        val page = normalizeEmbeddedUrls(html)
        val direct = (watchPageRegex(WATCH_MEDIA_PATTERN).find(page)?.groupValues?.getOrNull(1)
            ?: watchPageRegex(WATCH_MEDIA_FALLBACK_PATTERN).find(page)?.groupValues?.getOrNull(1))
            ?.let { resolveUrl(it, pageUrl) }
            ?: return null
        val headers = pageHeaders(pageUrl)
        val kid = watchPageRegex(WATCH_KID_PATTERN).find(page)?.groupValues?.getOrNull(1)
        val key = watchPageRegex(WATCH_KEY_PATTERN).find(page)?.groupValues?.getOrNull(1)
        val licence = findLicence(page)
        val drm = when {
            kid != null && key != null -> clearKeyConfig(kid, key)
            licence != null -> licence.let { match ->
                resolveUrl(match.url, pageUrl)?.let { url ->
                    DrmConfig(scheme = match.scheme, licenseUrl = url, headers = headers)
                }
            }
            else -> null
        }
        return ResolvedWatchStream(
            url = direct,
            headers = headers,
            drm = drm
        )
    }

    /**
     * Player configs are inlined in script tags, so URLs arrive with escaped
     * slashes (`https:\/\/…`) and ampersands (`\u0026`, `&amp;`). Matching the
     * raw HTML misses every URL on pages that escape them.
     */
    private fun normalizeEmbeddedUrls(html: String): String = html
        .replace("\\/", "/")
        .replace("\\u002F", "/", ignoreCase = true)
        .replace("\\u0026", "&", ignoreCase = true)
        .replace("&#x2F;", "/", ignoreCase = true)
        .replace("&#47;", "/")
        .replace("&amp;", "&")
        .replace("&#x26;", "&", ignoreCase = true)

    private fun resolveUrl(raw: String, baseUrl: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) return trimmed
        val base = baseUrl.toHttpUrlOrNull() ?: return null
        return runCatching { base.resolve(trimmed)?.toString() }.getOrNull()
    }

    /**
     * Licence endpoints frequently enforce the page's own origin, and Media3's
     * DRM callback sends only what is configured here.
     */
    private fun pageHeaders(pageUrl: String): Map<String, String> =
        withOrigin(mapOf("Referer" to pageUrl), pageUrl)

    private fun withOrigin(headers: Map<String, String>, url: String): Map<String, String> {
        val parsed = url.toHttpUrlOrNull() ?: return headers
        if (headers.keys.any { it.equals("Origin", ignoreCase = true) }) return headers
        val defaultPort = if (parsed.scheme == "https") 443 else 80
        val origin = buildString {
            append(parsed.scheme).append("://").append(parsed.host)
            if (parsed.port != defaultPort) append(':').append(parsed.port)
        }
        return headers + ("Origin" to origin)
    }

    private data class LicenceMatch(val scheme: DrmScheme, val url: String)

    private fun findLicence(page: String): LicenceMatch? {
        watchPageRegex(WATCH_LICENSE_PATTERN).find(page)?.let { match ->
            val keyName = match.groupValues[1]
            val url = match.groupValues[2]
            val scheme = DrmScheme.fromId(keyName)
                ?: DrmScheme.fromId(url)
                ?: schemeFromPage(page)
                ?: DrmScheme.WIDEVINE
            return LicenceMatch(scheme, url)
        }
        // DASH <ms:laurl> carries the endpoint as element text, not an attribute.
        watchPageRegex(WATCH_LAURL_ELEMENT_PATTERN).find(page)?.let { match ->
            val url = match.groupValues[1]
            return LicenceMatch(DrmScheme.fromId(url) ?: schemeFromPage(page) ?: DrmScheme.WIDEVINE, url)
        }
        return null
    }

    private fun schemeFromPage(page: String): DrmScheme? = when {
        page.contains("edef8ba9", ignoreCase = true) || page.contains("widevine", ignoreCase = true) ->
            DrmScheme.WIDEVINE
        page.contains("9a04f079", ignoreCase = true) || page.contains("playready", ignoreCase = true) ->
            DrmScheme.PLAYREADY
        page.contains("e2719d58", ignoreCase = true) || page.contains("clearkey", ignoreCase = true) ->
            DrmScheme.CLEARKEY
        else -> null
    }

    /**
     * Protection declared by the manifest itself. Media3 ignores DASH
     * `<ms:laurl>` and HLS `SESSION-KEY` licence endpoints, so a direct
     * encrypted `.mpd`/`.m3u8` would otherwise fail with a generic source
     * error. The probe already downloaded the manifest, so this only parses it.
     */
    fun manifestDrm(probe: StreamProbe, requestHeaders: Map<String, String> = emptyMap()): ManifestDrm? {
        val body = probe.manifest ?: return null
        return parseManifestDrm(body, probe.url, requestHeaders)
    }

    internal fun parseManifestDrm(
        manifest: String,
        manifestUrl: String,
        requestHeaders: Map<String, String> = emptyMap()
    ): ManifestDrm? {
        val text = normalizeEmbeddedUrls(manifest)
        return when {
            text.contains("<MPD", ignoreCase = true) ||
                text.contains("urn:mpeg:dash", ignoreCase = true) -> parseDashDrm(text, manifestUrl, requestHeaders)
            text.contains("#EXTM3U", ignoreCase = true) -> parseHlsDrm(text, manifestUrl, requestHeaders)
            else -> null
        }
    }

    private fun parseDashDrm(
        manifest: String,
        manifestUrl: String,
        requestHeaders: Map<String, String>
    ): ManifestDrm? {
        val protectionBlocks = watchPageRegex(DASH_PROTECTION_BLOCK_PATTERN)
            .findAll(manifest)
            .map { it.value }
            .toList()
        val cenc = manifest.contains("urn:mpeg:dash:mp4protection:2011", ignoreCase = true)
        val hasPssh = manifest.contains("<cenc:pssh", ignoreCase = true) ||
            manifest.contains("default_KID", ignoreCase = true)
        if (protectionBlocks.isEmpty() && !cenc && !hasPssh) return null
        val scheme = protectionBlocks.asSequence()
            .mapNotNull { block ->
                watchPageRegex(DASH_SCHEME_URI_PATTERN).find(block)?.groupValues?.getOrNull(1)
            }
            .mapNotNull { DrmScheme.fromId(it) }
            .firstOrNull()
            ?: DrmScheme.fromId(
                watchPageRegex(DASH_SCHEME_URI_PATTERN).find(manifest)?.groupValues?.getOrNull(1)
            )
            ?: schemeFromPage(manifest)
        val licence = findLicence(manifest)
        val licenceUrl = licence?.let { resolveUrl(it.url, manifestUrl) }
        if (licence != null && licenceUrl != null) {
            return ManifestDrm(
                protected = true,
                drm = DrmConfig(
                    scheme = licence.scheme,
                    licenseUrl = licenceUrl,
                    headers = withOrigin(requestHeaders, manifestUrl)
                ),
                detail = licence.scheme.name
            )
        }
        return ManifestDrm(protected = true, detail = scheme?.name ?: if (cenc) "CENC" else null)
    }

    private fun parseHlsDrm(
        manifest: String,
        manifestUrl: String,
        requestHeaders: Map<String, String>
    ): ManifestDrm? {
        val keyTags = watchPageRegex(HLS_KEY_TAG_PATTERN)
            .findAll(manifest)
            .map { it.groupValues[1] }
            .toList()
        if (keyTags.isEmpty()) return null
        val headers = withOrigin(requestHeaders, manifestUrl)
        var protected = false
        var unsupported: String? = null
        for (tag in keyTags) {
            val attrs = watchPageRegex(HLS_ATTRIBUTE_PATTERN).findAll(tag).associate {
                it.groupValues[1].uppercase() to it.groupValues[2].trim('"')
            }
            // AES-128 is plain HTTP encryption that Media3 decrypts itself;
            // only the SAMPLE-AES family needs a DRM session.
            if (!attrs["METHOD"].orEmpty().startsWith("SAMPLE-AES", ignoreCase = true)) continue
            protected = true
            val keyFormat = attrs["KEYFORMAT"].orEmpty()
            val scheme = DrmScheme.fromId(keyFormat)
            if (scheme == null) {
                // A missing KEYFORMAT is Apple FairPlay, which Android cannot play.
                unsupported = unsupported ?: if (keyFormat.isBlank()) "FairPlay" else keyFormat
                continue
            }
            val uri = attrs["URI"].orEmpty()
            decodeDataUri(uri)?.let { json ->
                return ManifestDrm(
                    protected = true,
                    drm = DrmConfig(scheme = scheme, licenseJson = json),
                    detail = scheme.name
                )
            }
            val licenceUrl = resolveUrl(uri, manifestUrl) ?: continue
            return ManifestDrm(
                protected = true,
                drm = DrmConfig(scheme = scheme, licenseUrl = licenceUrl, headers = headers),
                detail = scheme.name
            )
        }
        return if (protected) ManifestDrm(protected = true, detail = unsupported) else null
    }

    /** ClearKey HLS sometimes inlines the key JSON as a `data:` URI. */
    private fun decodeDataUri(uri: String): String? {
        if (!uri.startsWith("data:", ignoreCase = true)) return null
        val meta = uri.substringAfter("data:").substringBefore(',')
        val payload = uri.substringAfter(',', "")
        if (payload.isBlank()) return null
        return if (meta.contains("base64", ignoreCase = true)) {
            runCatching { payload.decodeBase64()?.utf8() }.getOrNull()
        } else {
            runCatching { java.net.URLDecoder.decode(payload, "UTF-8") }.getOrNull()
        }
    }

    private fun clearKeyConfig(kidHex: String, keyHex: String): DrmConfig? {
        val kid = hexBytes(kidHex) ?: return null
        val key = hexBytes(keyHex) ?: return null
        fun encode(bytes: ByteArray): String = okio.ByteString.of(*bytes).base64Url()
        val json = """{"keys":[{"kty":"oct","kid":"${encode(kid)}","k":"${encode(key)}"}],"type":"temporary"}"""
        return DrmConfig(scheme = DrmScheme.CLEARKEY, licenseJson = json)
    }

    private fun hexBytes(raw: String): ByteArray? {
        val clean = raw.trim().removePrefix("0x").removePrefix("0X")
        if (clean.length % 2 != 0) return null
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(clean[i * 2], 16)
            val lo = Character.digit(clean[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private fun watchPageRegex(pattern: String): Regex =
        Regex(pattern, setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    private val watchPageCache = mutableMapOf<String, Pair<ResolvedWatchStream?, Long>>()

    /** `GET /subtitles/{type}/{id}.json` for addons that expose the subtitle resource. */
    suspend fun fetchSubtitles(baseUrl: String, type: String, id: String): List<AddonSubtitle> {
        val url = resourceUrl(baseUrl, "subtitles", type, id) ?: return emptyList()
        val json = JSONObject(getText(url, MAX_RESOURCE_BYTES))
        val arr = json.optJSONArray("subtitles") ?: return emptyList()
        val count = arr.length().coerceAtMost(MAX_SUBTITLE_TRACKS)
        return (0 until count).mapNotNull { i ->
            arr.optJSONObject(i)?.let { AddonSubtitle.fromJson(it) }
        }
    }

    /**
     * `GET /catalog/{type}/{id}.json`, or `/catalog/{type}/{id}/name=value&…json`
     * when a selection group is active. Ids like `tv_Latino (Spanish)` and values
     * like `United States` must be percent-encoded or OkHttp rejects the URL.
     */
    suspend fun fetchCatalog(
        baseUrl: String,
        type: String,
        catalogId: String,
        extras: Map<String, String> = emptyMap(),
        skip: Int = 0
    ): List<LiveChannel> {
        val url = catalogUrl(baseUrl, type, catalogId, extras, skip) ?: return emptyList()
        val metas = JSONObject(getText(url, MAX_RESOURCE_BYTES)).optJSONArray("metas") ?: return emptyList()
        val count = metas.length().coerceAtMost(MAX_CATALOG_CHANNELS)
        return (0 until count).mapNotNull { i ->
            val entry = metas.optJSONObject(i) ?: return@mapNotNull null
            val id = entry.stringOrNull("id") ?: return@mapNotNull null
            val name = entry.stringOrNull("name") ?: return@mapNotNull null
            // Promo cards ("Upgrade to Premium") are not channels.
            val category = entry.stringOrNull("category")
            if (category.equals("Premium", ignoreCase = true)) return@mapNotNull null
            LiveChannel(
                id = id,
                name = name,
                type = entry.stringOrNull("type") ?: type,
                addonUrl = baseUrl,
                poster = entry.stringOrNull("poster") ?: entry.stringOrNull("background"),
                description = entry.stringOrNull("description"),
                releaseInfo = entry.stringOrNull("releaseInfo"),
                category = category
            )
        // FayaTV repeats the same channel several times in one catalog; duplicate
        // ids also collide as Compose list keys.
        }.distinctBy { it.id }
    }

    private fun baseBuilder(baseUrl: String): okhttp3.HttpUrl? {
        val manifest = AddonSource.normalize(baseUrl) ?: return null
        val base = manifest.removeSuffix("/manifest.json")
        return base.toHttpUrlOrNull()
    }

    private fun resourceUrl(baseUrl: String, resource: String, type: String, id: String): String? {
        val builder = baseBuilder(baseUrl) ?: return null
        return builder.newBuilder()
            .addPathSegment(resource)
            .addPathSegment(type)
            .addPathSegment("$id.json")
            .build()
            .toString()
    }

    private fun catalogUrl(
        baseUrl: String,
        type: String,
        catalogId: String,
        extras: Map<String, String>,
        skip: Int
    ): String? {
        val builder = baseBuilder(baseUrl) ?: return null
        val segments = StringBuilder()
        extras.forEach { (name, value) ->
            // The addon's own option values win; skip is appended last.
            if (name.isBlank() || value.isBlank() || name == "skip") return@forEach
            if (segments.isNotEmpty()) segments.append('&')
            segments.append(encode(name)).append('=').append(encode(value))
        }
        if (skip > 0) {
            if (segments.isNotEmpty()) segments.append('&')
            segments.append("skip=").append(skip)
        }
        val path = builder.newBuilder().addPathSegment("catalog").addPathSegment(type)
        if (segments.isEmpty()) {
            path.addPathSegment("$catalogId.json")
        } else {
            // Values are already percent-encoded; addEncodedPathSegment avoids %2520.
            path.addPathSegment(catalogId).addEncodedPathSegment("$segments.json")
        }
        return runCatching { path.build().toString() }.getOrNull()
    }

    /** Percent-encodes an extra value for the catalog path; spaces stay `%20`. */
    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    /**
     * Cheap liveness check run before handing a live link to the player. Addons
     * publish dead CDN links (404, or 403 on an expired `hdntl` token that is
     * cached inside their HLS master), so probing the master — and its first
     * variant for HLS — lets the app skip to a working mirror instead of
     * failing after the player has already opened.
     *
     * Redirects are followed manually so shortened links (jmp2.uk, bit.ly) are
     * identified as HLS from the final URL and their relative variants resolve
     * against the redirect target, not the short link.
     *
     * @return [StreamProbe.url] is the final absolute URL; [StreamProbe.error]
     *   is null when that URL looks playable.
     */
    suspend fun probeStream(
        url: String,
        headers: Map<String, String>,
        userAgent: String = Http.BROWSER_USER_AGENT
    ): StreamProbe =
        withContext(Dispatchers.IO) {
            val httpUrl = url.toHttpUrlOrNull()
                ?: return@withContext StreamProbe(url, "invalid stream URL")
            // Nothing is re-probed inside its refusal window: a gone link is
            // reported as gone (so the caller skips to the next mirror) and a
            // rate-limited one as 429 without touching the provider again.
            SessionUrlMemory.blockReason(url)?.let { reason ->
                val gone = SessionUrlMemory.isUnavailable(url)
                return@withContext StreamProbe(
                    url,
                    "link $reason",
                    if (gone) 410 else 429
                )
            }
            // The probe must look like the player: providers that whitelist an
            // app UA answer 403 to a browser UA, which used to read as a dead
            // link and blocked the tune before playback could even try. The
            // merge keeps the UA to a single header when the addon supplies one
            // in different casing (`user-agent`).
            val requestHeaders = StreamUrls.mergeHeaders(
                mapOf("User-Agent" to userAgent.ifBlank { Http.BROWSER_USER_AGENT }),
                headers
            )
            fun request(target: okhttp3.HttpUrl): Request = Request.Builder()
                .url(target)
                .header("Accept", "*/*")
                .apply { requestHeaders.forEach { (k, v) -> if (k.isNotBlank()) header(k, v) } }
                .build()
            runCatching {
                probeClient.awaitRedirects(request(httpUrl)).use { resolved ->
                    val response = resolved.response
                    if (response.code !in 200..299) {
                        if (response.code == 404 || response.code == 410) {
                            SessionUrlMemory.markUnavailable(url)
                        } else if (response.code == 429) {
                            SessionUrlMemory.markLimited(
                                url,
                                parseRetryAfterMs(response.header("Retry-After"), System.currentTimeMillis())
                            )
                        }
                        return@withContext StreamProbe(
                            url,
                            "server replied HTTP ${response.code}",
                            response.code
                        )
                    }
                    val finalUrl = resolved.finalUrl
                    val finalHttp = finalUrl.toHttpUrlOrNull()
                        ?: return@withContext StreamProbe(url, "invalid redirect target")
                    val contentType = resolved.contentType.orEmpty()
                    var kind = StreamUrls.kindOf(finalUrl, contentType)
                    var sniffedManifest: String? = null
                    if (kind == null) {
                        // An extensionless endpoint labeled octet-stream can still
                        // be a manifest. Sniff a small prefix here so the player
                        // does not fetch the same URL a second time to decide.
                        val responseBody = response.body
                        if (responseBody != null) {
                            val stream = responseBody.byteStream()
                            try {
                                val head = ByteArray(4096)
                                var headLength = 0
                                while (headLength < head.size) {
                                    val read = stream.read(head, headLength, head.size - headLength)
                                    if (read < 0) break
                                    headLength += read
                                }
                                val prefix = String(head, 0, headLength, Charsets.UTF_8)
                                kind = StreamUrls.kindOf(finalUrl, contentType, prefix)
                                if (kind == StreamKind.HLS || kind == StreamKind.DASH) {
                                    val out = ByteArrayOutputStream()
                                    out.write(head, 0, headLength)
                                    val chunk = ByteArray(16 * 1024)
                                    while (true) {
                                        val read = stream.read(chunk)
                                        if (read < 0) break
                                        if (out.size() + read > 512 * 1024) {
                                            throw IOException("Response exceeds 512 KiB probe limit")
                                        }
                                        out.write(chunk, 0, read)
                                    }
                                    sniffedManifest = String(out.toByteArray(), Charsets.UTF_8)
                                }
                            } finally {
                                stream.close()
                            }
                        }
                    }
                    if (kind == null) {
                        return@withContext StreamProbe(finalUrl, kind = null, kindChecked = true)
                    }
                    if (kind == StreamKind.SMOOTH) {
                        return@withContext StreamProbe(finalUrl, kind = kind, kindChecked = true)
                    }
                    val isDash = kind == StreamKind.DASH
                    val body = sniffedManifest ?: response.bodyStringCapped(512 * 1024)
                    if (isDash) {
                        // The manifest body carries <ContentProtection>/<ms:laurl>,
                        // which Media3 ignores; the caller parses it for DRM.
                        return@withContext if (body.isBlank()) {
                            StreamProbe(finalUrl, "empty manifest", kind = kind, kindChecked = true)
                        } else {
                            StreamProbe(finalUrl, manifest = body, kind = kind, kindChecked = true)
                        }
                    }
                    if (body.isBlank()) {
                        return@withContext StreamProbe(finalUrl, "empty playlist", kind = kind, kindChecked = true)
                    }
                    // Some CDNs answer with a header-only master (no variants) that
                    // would leave the player spinning forever.
                    if (!body.contains("#EXT-X-STREAM-INF") && !body.contains("#EXTINF")) {
                        return@withContext StreamProbe(finalUrl, "empty playlist", kind = kind, kindChecked = true)
                    }
                    // Media playlists point straight at segments; only masters list variants.
                    if (!body.contains("#EXT-X-STREAM-INF")) {
                        return@withContext StreamProbe(finalUrl, manifest = body, kind = kind, kindChecked = true)
                    }
                    val variant = body.lineSequence()
                        .map(String::trim)
                        .firstOrNull { it.startsWith("http") || (it.isNotBlank() && !it.startsWith("#")) }
                        ?: return@withContext StreamProbe(
                            finalUrl,
                            manifest = body,
                            kind = kind,
                            kindChecked = true
                        )
                    val variantUrl = finalHttp.resolve(variant)
                        ?: return@withContext StreamProbe(
                            finalUrl,
                            manifest = body,
                            kind = kind,
                            kindChecked = true
                        )
                    probeClient.awaitRedirects(request(variantUrl)).use { copy ->
                        if (copy.code !in 200..299) {
                            if (copy.code == 404 || copy.code == 410) {
                                SessionUrlMemory.markUnavailable(variantUrl.toString())
                            } else if (copy.code == 429) {
                                SessionUrlMemory.markLimited(
                                    variantUrl.toString(),
                                    parseRetryAfterMs(
                                        copy.response.header("Retry-After"),
                                        System.currentTimeMillis()
                                    )
                                )
                            }
                            StreamProbe(
                                url,
                                "link expired (HTTP ${copy.code})",
                                copy.code,
                                kind = kind,
                                kindChecked = true
                            )
                        } else {
                            // Some packagers put SAMPLE-AES KEY tags only in the
                            // media playlist, not in the master.
                            val variantBody = copy.response.bodyStringCapped(256 * 1024)
                            val combined = if (variantBody.contains("#EXT-X-KEY", ignoreCase = true)) {
                                "$body\n$variantBody"
                            } else {
                                body
                            }
                            StreamProbe(
                                finalUrl,
                                manifest = combined,
                                kind = kind,
                                kindChecked = true
                            )
                        }
                    }
                }
            }.getOrElse { t -> StreamProbe(url, t.message ?: "unreachable") }
        }

    /**
     * Final absolute URL of a short link, bounded like a probe. Returns [url]
     * untouched when the chain cannot be walked, so playback can still try the
     * link as given.
     */
    suspend fun resolveFinalUrl(
        url: String,
        headers: Map<String, String>,
        userAgent: String = Http.BROWSER_USER_AGENT
    ): String = resolveSource(url, headers, userAgent).url

    /**
     * Direct destination of a source plus the container it serves. Addon links
     * are frequently a short link (`jmp2.uk/…`) or a token endpoint
     * (`/play/<id>`, `.php`) with no media extension; Media3 resolves HLS/DASH
     * relative URIs against the URL it is handed, so the redirect target has to
     * be walked and the response type remembered before the player opens it.
     *
     * When the chain or the response cannot be read, the original URL is
     * returned so playback still gets a chance.
     */
    suspend fun resolveSource(
        url: String,
        headers: Map<String, String>,
        userAgent: String = Http.BROWSER_USER_AGENT
    ): SourceResolution =
        withContext(Dispatchers.IO) {
            val httpUrl = url.toHttpUrlOrNull()
                ?: return@withContext SourceResolution(url)
            if (SessionUrlMemory.blockReason(url) != null) return@withContext SourceResolution(url)
            val requestHeaders = StreamUrls.mergeHeaders(
                mapOf("User-Agent" to userAgent.ifBlank { Http.BROWSER_USER_AGENT }),
                headers
            )
            val request = Request.Builder()
                .url(httpUrl)
                .header("Accept", "*/*")
                .apply { requestHeaders.forEach { (k, v) -> if (k.isNotBlank()) header(k, v) } }
                .build()
            runCatching {
                probeClient.awaitRedirects(request).use { resolved ->
                    if (resolved.code == 404 || resolved.code == 410) {
                        SessionUrlMemory.markUnavailable(url)
                    } else if (resolved.code == 429) {
                        SessionUrlMemory.markLimited(
                            url,
                            parseRetryAfterMs(
                                resolved.response.header("Retry-After"),
                                System.currentTimeMillis()
                            )
                        )
                    }
                    val contentType = resolved.contentType
                    var kind = StreamUrls.kindOf(resolved.finalUrl, contentType)
                    if (kind == null && resolved.code in 200..299) {
                        // A token endpoint may answer octet-stream; the manifest
                        // prefix is then the only honest evidence of the format.
                        val prefix = runCatching { resolved.response.bodyStringCapped(4096) }
                            .getOrDefault("")
                        kind = StreamUrls.kindOf(resolved.finalUrl, contentType, prefix)
                    }
                    SourceResolution(resolved.finalUrl, kind, contentType)
                }
            }.getOrDefault(SourceResolution(url))
        }

    /**
     * Downloads an addon JSON reply with a hard byte cap. Huge addon payloads
     * (unbounded catalogs, broken mirrors serving HTML) must fail with a clean
     * error instead of exhausting the heap on a 32-bit TV box.
     */
    private suspend fun getText(
        url: String,
        maxBytes: Int,
        accept: String = "application/json,text/plain,*/*"
    ): String = withContext(Dispatchers.IO) {
        // A resource this session already saw 404 or 429 is skipped instead of
        // being dialled again; the search reports it and the next source runs.
        SessionUrlMemory.blockReason(url)?.let { throw IOException("addon skipped · $it") }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", Http.BROWSER_USER_AGENT)
            .header("Accept", accept)
            .build()
        Http.client.await(request).use { response ->
            val body = response.body
            if (response.code !in 200..299) {
                if (response.code == 404 || response.code == 410) {
                    SessionUrlMemory.markUnavailable(url)
                } else if (response.code == 429) {
                    SessionUrlMemory.markLimited(
                        url,
                        parseRetryAfterMs(response.header("Retry-After"), System.currentTimeMillis())
                    )
                }
                // Only read a small slice of the error page for a readable message.
                val snippet = body?.byteStream()?.readLimited(MAX_ERROR_BODY_BYTES) ?: ""
                throw IOException("HTTP ${response.code} from addon" + if (snippet.isNotBlank()) ": $snippet" else "")
            }
            val source = body ?: throw IOException("Empty response from addon")
            source.byteStream().readLimited(maxBytes)
        }
    }
}

/** 2 MiB is generous for a manifest; anything bigger is not a real addon. */
private const val MAX_MANIFEST_BYTES = 2 * 1024 * 1024

/** Stream/subtitle/catalog replies are capped at 4 MiB. */
private const val MAX_RESOURCE_BYTES = 4 * 1024 * 1024

private const val MAX_ERROR_BODY_BYTES = 4 * 1024

private const val MAX_SUBTITLE_TRACKS = 100
private const val MAX_CATALOG_CHANNELS = 500
private const val MAX_CATALOGS = 256
private const val MAX_WATCH_PAGE_BYTES = 1024 * 1024
private const val WATCH_PAGE_TTL_MS = 10 * 60 * 1000L

private const val WATCH_MEDIA_PATTERN =
    """["']?(?:fileUrl|videoUrl|streamUrl|playlistUrl|manifestUrl)["']?\s*[:=]\s*["'](https?://[^"'\s]+\.(?:mpd|m3u8|mp4)[^"'\s]*)["']"""
private const val WATCH_MEDIA_FALLBACK_PATTERN =
    """["']?(?:fileUrl|videoUrl|streamUrl|playlistUrl|manifestUrl)["']?\s*[:=]\s*["'](https?://[^"'\s]+)["']"""
private const val WATCH_KID_PATTERN =
    """["']?(?:kid|keyId)["']?\s*[:=]\s*["']([0-9a-f]{32})["']"""
private const val WATCH_KEY_PATTERN =
    """["']?(?:key|decryptionKey)["']?\s*[:=]\s*["']([0-9a-f]{32})["']"""
private const val WATCH_LICENSE_PATTERN =
    """["']?(playreadyLicenseUrl|widevineLicenseUrl|drmLicenseUrl|licenseServerUri|licenseServer|license_url|licenseUrl|licenceUrl|la_url|laurl)["']?\s*[:=]\s*["']((?:https?:)?//[^"'\s]+|/[^"'\s]+)["']"""
private const val WATCH_LAURL_ELEMENT_PATTERN =
    """<(?:[\w.-]+:)?laurl[^>]*>\s*([^<\s]+)\s*<"""
private const val DASH_PROTECTION_BLOCK_PATTERN =
    """<[\w.-]*:?ContentProtection\b[^>]*(?:/>|>.*?</[\w.-]*:?ContentProtection\s*>)"""
private const val DASH_SCHEME_URI_PATTERN = """schemeIdUri\s*=\s*["']([^"']+)["']"""
private const val HLS_KEY_TAG_PATTERN = """#EXT-X-(?:SESSION-)?KEY:([^\r\n]+)"""
private const val HLS_ATTRIBUTE_PATTERN = """([A-Za-z0-9-]+)=("[^"]*"|[^,]*)"""

private fun java.io.InputStream.readLimited(maxBytes: Int): String {
    val out = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
    val chunk = ByteArray(8 * 1024)
    var total = 0
    while (true) {
        if (total >= maxBytes) throw IOException("Addon response exceeds ${maxBytes / 1024 / 1024} MiB limit")
        val read = read(chunk, 0, minOf(chunk.size, maxBytes - total))
        if (read < 0) break
        total += read
        out.write(chunk, 0, read)
    }
    return String(out.toByteArray(), Charsets.UTF_8)
}

private fun JSONArray?.stringList(): List<String> {
    val arr = this ?: return emptyList()
    return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
}

/** Extra option lists are strings, but some addons ship `{ "name": … }` objects. */
private fun JSONArray?.optionList(): List<String> {
    val arr = this ?: return emptyList()
    return (0 until arr.length()).mapNotNull { index ->
        arr.optString(index).takeIf { it.isNotBlank() }
            ?: arr.optJSONObject(index)?.stringOrNull("value")
            ?: arr.optJSONObject(index)?.stringOrNull("name")?.takeIf { it.isNotBlank() }
    }
}

private fun JSONObject.asMap(): Map<String, Any> = keys().asSequence().associateWith { key ->
    when (val value = opt(key)) {
        null, JSONObject.NULL -> ""
        is JSONObject -> value.asMap()
        is JSONArray -> (0 until value.length()).mapNotNull { index ->
            when (val entry = value.opt(index)) {
                is JSONObject -> entry.asMap()
                is String -> entry
                else -> null
            }
        }
        else -> value
    }
}
