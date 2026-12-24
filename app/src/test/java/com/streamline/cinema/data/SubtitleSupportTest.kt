package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleSupportTest {

    @Test
    fun parsesValidTmdbReferences() {
        assertEquals(TmdbSubtitleQuery(550), TmdbSubtitleId.parse("tmdb:550"))
        assertEquals(TmdbSubtitleQuery(1399, 1, 2), TmdbSubtitleId.parse("tmdb:1399:1:2"))
        assertEquals(TmdbSubtitleQuery(1399, 0, 1), TmdbSubtitleId.parse("TMDB:1399:0:1"))
    }

    @Test
    fun rejectsInvalidTmdbReferences() {
        listOf(
            "", "tt0133093", "tmdb", "tmdb:", "tmdb:0", "tmdb:-1", "tmdb:550:1",
            "tmdb:1399:1:0", "tmdb:abc", "tmdb:1399:1:2:3", "tmdb:1399:1:2:",
            "imdb:tt0133093", "tmdb:550:abc:2"
        ).forEach { raw -> assertNull("expected reject for $raw", TmdbSubtitleId.parse(raw)) }
    }

    @Test
    fun mapsProviderLanguageNamesToThreeLetterCodes() {
        assertEquals("eng", SubtitleLanguages.code("English"))
        assertEquals("spa", SubtitleLanguages.code("Spanish"))
        assertEquals("spa", SubtitleLanguages.code("es-MX"))
        assertEquals("fre", SubtitleLanguages.code("fra"))
        assertEquals("ger", SubtitleLanguages.code("German"))
        assertEquals("hin", SubtitleLanguages.code("Hindi"))
        assertEquals("und", SubtitleLanguages.code(""))
        assertEquals("und", SubtitleLanguages.code("Klingon"))
    }

    @Test
    fun subtitleUriHoldsUrlAndRegistryHoldsHeadersAndTarget() {
        val target = SeriesEpisodeTarget(2, 5)
        val encoded = SubtitleUris.encode(
            "https://cdn.example/show.zip",
            zip = true,
            headers = mapOf("Authorization" to "Bearer token"),
            target = target
        )
        assertEquals(true, encoded.startsWith("subzip://"))
        assertEquals("https://cdn.example/show.zip", SubtitleUris.decode(encoded))
        assertEquals(mapOf("Authorization" to "Bearer token"), SubtitleUriRegistry.headersFor(encoded))
        assertEquals(target, SubtitleUriRegistry.targetFor(encoded))
        SubtitleUriRegistry.retain(emptySet())
        assertEquals(emptyMap<String, String>(), SubtitleUriRegistry.headersFor(encoded))
        assertNull(SubtitleUriRegistry.targetFor(encoded))
    }
}
