package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Offline rules for addon URLs, content ids and label parsing. Live checks against
 * the Hyper addon live in StremioAddonLiveTest under the `integrationTest` task.
 */
class StremioAddonTest {

    @Test
    fun normalizeAcceptsBaseAndManifestUrls() {
        val expected = "https://hyper.stravo.site/local/manifest.json"
        assertEquals(expected, AddonSource.normalize("https://hyper.stravo.site/local"))
        assertEquals(expected, AddonSource.normalize("https://hyper.stravo.site/local/"))
        assertEquals(expected, AddonSource.normalize("https://hyper.stravo.site/local/manifest.json"))
        assertEquals(expected, AddonSource(url = expected).manifestUrl)
        assertEquals(expected, AddonSource(url = "https://hyper.stravo.site/local").manifestUrl)
        assertEquals(null, AddonSource.normalize("hyper.stravo.site/local"))
    }

    @Test
    fun tmdbIdsLeadAndTheTranslatedImdbFollows() {
        val movie = CatalogItem(
            tmdbId = 414906,
            type = MediaType.MOVIE,
            title = "The Batman",
            imdbId = "tt1877830"
        )
        assertEquals(
            listOf("tmdb:414906", "tt1877830"),
            StremioAddons.contentIds(movie, null, null)
        )
        val episode = movie.copy(type = MediaType.TV, imdbId = "tt0944947")
        assertEquals(
            listOf("tmdb:414906:2:5", "tt0944947:2:5"),
            StremioAddons.contentIds(episode, 2, 5)
        )
        // Items enriched without an IMDb id still query the TMDB id.
        assertEquals(
            listOf("tmdb:414906"),
            StremioAddons.contentIds(movie.copy(imdbId = ""), null, null)
        )
    }

    @Test
    fun subtitleFallbackKeepsTheImdbIdForTtOnlyAddons() {
        // OpenSubtitles matches `tt…` only, so the TMDB id alone would miss it.
        val item = CatalogItem(
            tmdbId = 414906, type = MediaType.MOVIE, title = "The Batman", imdbId = "tt1877830"
        )
        assertEquals(listOf("tmdb:414906", "tt1877830"), StremioAddons.contentIds(item, null, null))
    }

    @Test
    fun seriesWithoutEpisodeIsNeverSearchedAsS1E1() {
        val series = CatalogItem(tmdbId = 1399, type = MediaType.TV, title = "Game of Thrones")
        assertTrue(StremioAddons.contentIds(series, null, null).isEmpty())
        assertTrue(StremioAddons.contentIds(series, 3, null).isEmpty())
        assertEquals(listOf("tmdb:1399:3:4"), StremioAddons.contentIds(series, 3, 4))
    }

    @Test
    fun malformedImdbIdsAreNotQueried() {
        val item = CatalogItem(
            tmdbId = 550, type = MediaType.MOVIE, title = "Fight Club", imdbId = "tt-not-an-id"
        )
        assertEquals(listOf("tmdb:550"), StremioAddons.contentIds(item, null, null))
    }

    @Test
    fun streamsNamingAnotherEpisodeAreRejected() {
        val series = CatalogItem(tmdbId = 1399, type = MediaType.TV, title = "Game of Thrones")
        val wrong = StreamItem(
            name = "1080p", title = "Game of Thrones S02E01", url = "https://x/a.m3u8",
            externalUrl = null, behaviorHints = null
        )
        val right = wrong.copy(title = "Game of Thrones S03E04")
        val unlabelled = wrong.copy(title = "1080p · BluRay")
        assertFalse(StremioAddons.streamMatchesRequest(wrong, true, 3, 4))
        assertTrue(StremioAddons.streamMatchesRequest(right, true, 3, 4))
        assertTrue(StremioAddons.streamMatchesRequest(unlabelled, true, 3, 4))
        // A movie lookup must not accept an episode-labelled source.
        assertFalse(StremioAddons.streamMatchesRequest(wrong, false, null, null))
    }

    @Test
    fun advertisedEpisodeReadsCommonLabels() {
        fun stream(label: String) = StreamItem(
            name = null, title = label, url = "https://x/a.m3u8",
            externalUrl = null, behaviorHints = null
        )
        assertEquals(2 to 5, stream("Show.S02E05.1080p").advertisedEpisode())
        assertEquals(2 to 5, stream("Season 2 Episode 5").advertisedEpisode())
        assertEquals(2 to 5, stream("Show 2x05").advertisedEpisode())
        assertNull(stream("1080p · HDR").advertisedEpisode())
    }

    @Test
    fun subtitleSourcesAlwaysIncludeTheBuiltInDefault() {
        assertEquals(
            listOf(StremioAddons.DEFAULT_SUBTITLE_ADDON),
            StremioAddons.subtitleSources(emptyList())
        )
        assertEquals(
            listOf("https://subs.example/manifest.json", StremioAddons.DEFAULT_SUBTITLE_ADDON),
            StremioAddons.subtitleSources(listOf("https://subs.example/manifest.json"))
        )
    }

    @Test
    fun addonManifestStreamResourceIsDetected() {
        val streamOnly = AddonManifest(
            id = "a", name = "A", version = "1", description = null,
            resources = listOf("stream"), types = listOf("movie"), idPrefixes = null
        )
        val subtitleOnly = AddonManifest(
            id = "b", name = "B", version = "1", description = null,
            resources = listOf(mapOf("name" to "subtitles")), types = listOf("movie"), idPrefixes = null
        )
        assertTrue(streamOnly.supportsStreams)
        assertFalse(streamOnly.supportsSubtitles)
        assertFalse(subtitleOnly.supportsStreams)
        assertTrue(subtitleOnly.supportsSubtitles)
    }

    @Test
    fun liveChannelConvertsToCatalogItem() {
        val channel = LiveChannel(
            id = "tt123", name = "The Movie", type = "movie",
            addonUrl = "https://cinemeta/manifest.json", poster = "https://poster",
            description = "Overview", releaseInfo = "2024-01-01"
        )
        val item = channel.toCatalogItem("Cinemeta", MediaType.MOVIE)
        assertEquals(MediaType.MOVIE, item.type)
        assertEquals("The Movie", item.title)
        assertEquals("2024", item.year)
        assertEquals("Overview", item.overview)
        assertEquals("https://poster", item.posterUrl)
        assertEquals("tt123", item.imdbId)
        assertEquals("Cinemeta", item.source)
    }

    @Test
    fun numericLiveChannelIdBecomesTmdbId() {
        val channel = LiveChannel(
            id = "42", name = "Movie", type = "movie",
            addonUrl = "https://x/manifest.json"
        )
        assertEquals(42, channel.toCatalogItem("Addon", MediaType.MOVIE).tmdbId)
    }

    @Test
    fun nonNumericLiveChannelIdsGetUniqueSyntheticIds() {
        val first = LiveChannel(
            id = "tt1", name = "A", type = "movie", addonUrl = "https://a/manifest.json"
        ).toCatalogItem("Addon", MediaType.MOVIE)
        val second = LiveChannel(
            id = "tt2", name = "B", type = "movie", addonUrl = "https://a/manifest.json"
        ).toCatalogItem("Addon", MediaType.MOVIE)
        assertTrue(first.tmdbId != second.tmdbId)
        assertTrue(first.tmdbId < -1_000_000)
    }

    @Test
    fun addonCatalogConversionKeepsDistinctKeys() {
        val channels = listOf(
            LiveChannel(id = "tt1", name = "A", type = "movie", addonUrl = "https://a/manifest.json"),
            LiveChannel(id = "tt1", name = "A", type = "movie", addonUrl = "https://a/manifest.json")
        )
        val items = channels.map { it.toCatalogItem("Addon", MediaType.MOVIE) }
        assertEquals(1, items.distinctBy { it.key }.size)
    }

    @Test
    fun bareAddonCardFillsPosterAndMetadataFromTmdb() {
        val addonItem = LiveChannel(
            id = "tt123", name = "The Movie", type = "movie",
            addonUrl = "https://cinemeta/manifest.json"
        ).toCatalogItem("Cinemeta", MediaType.MOVIE, tmdbId = 42)
        assertTrue(addonItem.needsAddonMetadata())
        val tmdb = CatalogItem(
            tmdbId = 42, type = MediaType.MOVIE, title = "The Movie",
            year = "2024", releaseDate = "2024-05-01",
            overview = "Overview", posterUrl = "https://poster",
            rating = 7.5, genres = listOf("Action")
        )
        val filled = addonItem.fillAddonMetadataFrom(tmdb)
        assertEquals("https://poster", filled.posterUrl)
        assertEquals("Overview", filled.overview)
        assertEquals(7.5, filled.rating!!, 0.0)
        assertEquals("2024", filled.year)
        assertEquals(listOf("Action"), filled.genres)
        assertEquals("Cinemeta", filled.source)
        assertEquals(42, filled.tmdbId)
        assertFalse(filled.needsAddonMetadata())
    }

    @Test
    fun addonCardKeepsItsOwnPosterAndTitle() {
        val addonItem = LiveChannel(
            id = "tt123", name = "Addon Title", type = "movie",
            addonUrl = "https://cinemeta/manifest.json",
            poster = "https://addon-poster", description = "Addon overview"
        ).toCatalogItem("Cinemeta", MediaType.MOVIE, tmdbId = 42)
        val tmdb = CatalogItem(
            tmdbId = 42, type = MediaType.MOVIE, title = "TMDB Title",
            overview = "TMDB overview", posterUrl = "https://tmdb-poster",
            rating = 7.5, year = "2024", genres = listOf("Action")
        )
        val filled = addonItem.fillAddonMetadataFrom(tmdb)
        assertEquals("Addon Title", filled.title)
        assertEquals("https://addon-poster", filled.posterUrl)
        assertEquals("Addon overview", filled.overview)
        assertEquals(7.5, filled.rating!!, 0.0)
    }

    @Test
    fun addonSupportedExtrasDropsUnsupportedFilters() {
        val extras = mapOf("genre" to "Action", "country" to "US", "language" to "en")
        assertEquals(
            mapOf("genre" to "Action"),
            AddonFilters.supported(extras, setOf("genre", "year"))
        )
    }

    @Test
    fun streamAddonsFilterBySupportsStreams() {
        val addons = listOf(
            AddonSource(url = "https://stream.example/manifest.json", name = "Stream"),
            AddonSource(url = "https://subs.example/manifest.json", name = "Subs")
        )
        val manifests = mapOf(
            addons[0] to AddonManifest("s", "S", "1", null, listOf("stream"), listOf("movie"), null),
            addons[1] to AddonManifest("u", "U", "1", null, listOf("subtitles"), listOf("movie"), null)
        )
        assertEquals(listOf(addons[0]), AddonFilters.streamAddons(addons, manifests))
    }

    @Test
    fun subtitleAddonsFilterBySupportsSubtitles() {
        val addons = listOf(
            AddonSource(url = "https://stream.example/manifest.json", name = "Stream"),
            AddonSource(url = "https://subs.example/manifest.json", name = "Subs")
        )
        val manifests = mapOf(
            addons[0] to AddonManifest("s", "S", "1", null, listOf("stream"), listOf("movie"), null),
            addons[1] to AddonManifest("u", "U", "1", null, listOf("subtitles"), listOf("movie"), null)
        )
        assertEquals(listOf(addons[1]), AddonFilters.subtitleAddons(addons, manifests))
    }

    @Test
    fun addonFilterUpdateSetsAndClearsValues() {
        val start = mapOf("genre" to "Action")
        assertEquals(mapOf("genre" to "Action", "year" to "2024"), AddonFilters.update(start, "year", "2024"))
        assertEquals(emptyMap<String, String>(), AddonFilters.update(start, "genre", ""))
    }

    @Test
    fun subtitleSourcesDoNotFetchOpenSubtitlesTwice() {
        val sources = StremioAddons.subtitleSources(
            listOf(" https://opensubtitles-v3.strem.io/manifest.json/ ", "")
        )
        assertEquals(listOf(StremioAddons.DEFAULT_SUBTITLE_ADDON.trimEnd('/')), sources.map { it.trimEnd('/') })
        assertEquals(1, sources.size)
    }
}
