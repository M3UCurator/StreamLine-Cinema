package com.streamline.cinema.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleProvidersTest {

    @Test
    fun subdlMovieRequestUrlHasTmbdTypeAndLanguages() {
        val url = subdlSearchUrl(TmdbSubtitleQuery(550), "secret", listOf("en", "fr"))!!.toHttpUrl()
        assertEquals("api.subdl.com", url.host)
        assertEquals("/api/v1/subtitles", url.encodedPath)
        assertEquals("secret", url.queryParameter("api_key"))
        assertEquals("550", url.queryParameter("tmdb_id"))
        assertEquals("movie", url.queryParameter("type"))
        assertEquals("1", url.queryParameter("unpack"))
        assertEquals("30", url.queryParameter("subs_per_page"))
        assertEquals("custom_integration", url.queryParameter("client"))
        assertEquals("EN,FR", url.queryParameter("languages"))
        assertNull(url.queryParameter("season_number"))
        assertNull(url.queryParameter("episode_number"))
    }

    @Test
    fun subdlSeriesRequestUrlHasSeasonAndEpisode() {
        val url = subdlSearchUrl(TmdbSubtitleQuery(1396, 2, 5), "secret", listOf("en"))!!.toHttpUrl()
        assertEquals("1396", url.queryParameter("tmdb_id"))
        assertEquals("tv", url.queryParameter("type"))
        assertEquals("2", url.queryParameter("season_number"))
        assertEquals("5", url.queryParameter("episode_number"))
        assertEquals("EN", url.queryParameter("languages"))
    }

    @Test
    fun openSubtitlesMovieRequestUrlUsesTmdbIdAndMovieType() {
        val url = openSubtitlesSearchUrl(TmdbSubtitleQuery(550), listOf("fr", "en"))!!.toHttpUrl()
        assertEquals("api.opensubtitles.com", url.host)
        assertEquals("/api/v1/subtitles", url.encodedPath)
        assertEquals("550", url.queryParameter("tmdb_id"))
        assertEquals("movie", url.queryParameter("type"))
        assertEquals("en,fr", url.queryParameter("languages"))
        assertNull(url.queryParameter("parent_tmdb_id"))
        assertNull(url.queryParameter("season_number"))
        assertNull(url.queryParameter("episode_number"))
    }

    @Test
    fun openSubtitlesSeriesRequestUrlUsesParentTmdbIdAndEpisodeType() {
        val url = openSubtitlesSearchUrl(TmdbSubtitleQuery(1396, 2, 5), listOf("en", "de"))!!.toHttpUrl()
        assertEquals("1396", url.queryParameter("parent_tmdb_id"))
        assertEquals("episode", url.queryParameter("type"))
        assertEquals("2", url.queryParameter("season_number"))
        assertEquals("5", url.queryParameter("episode_number"))
        assertEquals("de,en", url.queryParameter("languages"))
        assertNull(url.queryParameter("tmdb_id"))
    }

    @Test
    fun subdlResponsePicksEpisodeUnpackFileAndFiltersLanguages() {
        val body = """
            {
              "status": true,
              "subtitles": [
                {
                  "release_name": "Show Season 1",
                  "name": "Show.S01.zip",
                  "language": "EN",
                  "url": "/subtitle/3197651-3213944.zip",
                  "unpack_files": [
                    {"season": 1, "episode": 1, "language": "EN", "name": "Show.S01E01.srt", "release_name": "Episode 1", "url": "/subtitle/parent/e1"},
                    {"season": 1, "episode": 2, "language": "EN", "name": "Show.S01E02.srt", "release_name": "Episode 2", "url": "/subtitle/parent/e2"}
                  ]
                },
                {
                  "release_name": "Show French",
                  "name": "Show.S01E02.zip",
                  "language": "FR",
                  "url": "/subtitle/french.zip"
                }
              ]
            }
        """.trimIndent()
        val results = parseSubdlResponse(body, TmdbSubtitleQuery(100, 1, 2), listOf("en"))
        assertEquals(1, results.size)
        val result = results.single()
        assertEquals("eng", result.lang)
        assertEquals("Episode 2", result.label)
        assertEquals("https://dl.subdl.com/subtitle/parent/e2", SubtitleUris.decode(result.url))
        assertTrue(result.url.startsWith("subraw://"))
        assertEquals("https://subdl.com/", result.headers["Referer"])
    }

    @Test
    fun subdlMovieZipUsesSubzipUriAndEnglishNameMapping() {
        val body = """
            {
              "status": true,
              "subtitles": [
                {
                  "release_name": "Inception 2010",
                  "name": "Inception.zip",
                  "language": "english",
                  "url": "/subtitle/3197651-3213944.zip"
                }
              ]
            }
        """.trimIndent()
        val results = parseSubdlResponse(body, TmdbSubtitleQuery(27205), listOf("en"))
        val result = results.single()
        assertEquals("eng", result.lang)
        assertTrue(result.url.startsWith("subzip://"))
        assertEquals("https://dl.subdl.com/subtitle/3197651-3213944.zip", SubtitleUris.decode(result.url))
    }

    @Test
    fun openSubtitlesResponseFiltersLanguagesAndEpisodeMismatches() {
        val body = """
            {
              "data": [
                {
                  "id": "999",
                  "attributes": {
                    "language": "en",
                    "release": "Show.S01E02.WEB",
                    "files": [{"file_id": 12345, "file_name": "Show.S01E02.srt"}],
                    "feature_details": {"season_number": 1, "episode_number": 2, "title": "Show"}
                  }
                },
                {
                  "id": "1000",
                  "attributes": {
                    "language": "fr",
                    "release": "Show.S01E02.FR",
                    "files": [{"file_id": 20000}],
                    "feature_details": {"season_number": 1, "episode_number": 2}
                  }
                },
                {
                  "id": "1001",
                  "attributes": {
                    "language": "en",
                    "release": "Show.S01E03",
                    "files": [{"file_id": 30000}],
                    "feature_details": {"season_number": 1, "episode_number": 3}
                  }
                },
                {
                  "id": "1002",
                  "attributes": {
                    "language": "en",
                    "release": "No files",
                    "feature_details": {"season_number": 1, "episode_number": 2}
                  }
                }
              ]
            }
        """.trimIndent()
        val results = parseOpenSubtitlesSearch(body, TmdbSubtitleQuery(1396, 1, 2), listOf("en"))
        assertEquals(1, results.size)
        assertEquals(12345, results.single().fileId)
        assertEquals("eng", results.single().subtitle.lang)
        assertEquals("Show.S01E02.WEB", results.single().subtitle.label)
    }

    @Test
    fun openSubtitlesDownloadLinkBecomesRawOrZipSubtitleUri() {
        val base = AddonSubtitle(url = "", lang = "eng", label = "Show.S01E02.WEB")
        val raw = parseOpenSubtitlesDownload(
            base,
            """{"link":"https://www.opensubtitles.com/download/abc/Show.S01E02.srt","file_name":"Show.S01E02.srt","remaining":97}"""
        )
        assertTrue(raw!!.url.startsWith("subraw://"))
        assertEquals("https://www.opensubtitles.com/download/abc/Show.S01E02.srt", SubtitleUris.decode(raw.url))
        assertEquals("eng", raw.lang)
        assertEquals("Show.S01E02.WEB", raw.label)
        assertEquals("StreamLineCinema v12.148", raw.headers["User-Agent"])

        val zip = parseOpenSubtitlesDownload(
            base,
            """{"link":"https://www.opensubtitles.com/download/abc/pack","file_name":"Show.S01E02.zip"}"""
        )
        assertTrue(zip!!.url.startsWith("subzip://"))
        assertEquals("https://www.opensubtitles.com/download/abc/pack", SubtitleUris.decode(zip.url))

        assertNull(parseOpenSubtitlesDownload(base, """{"file_name":"missing-link.srt"}"""))
        assertNull(parseOpenSubtitlesDownload(base, "not json"))
    }
}
