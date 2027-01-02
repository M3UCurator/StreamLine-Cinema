package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Title + year fallback matching for addon cards whose own id gave no TMDB record. */
class TmdbTitleMatchTest {

    private fun item(
        id: Int,
        title: String,
        year: String? = null,
        type: MediaType = MediaType.MOVIE
    ) = CatalogItem(tmdbId = id, type = type, title = title, year = year)

    @Test
    fun exactTitleAndYearMatchWins() {
        val candidates = listOf(
            item(1, "The Movie", "1999"),
            item(2, "The Movie", "2024"),
            item(3, "Another Movie", "2024")
        )
        assertEquals(2, bestTmdbTitleMatch("The Movie", "2024", MediaType.MOVIE, candidates)?.tmdbId)
    }

    @Test
    fun yearWithinOneIsAcceptedButTwoYearsApartIsRejected() {
        val near = listOf(item(1, "The Movie", "2023"))
        assertEquals(1, bestTmdbTitleMatch("The Movie", "2024", MediaType.MOVIE, near)?.tmdbId)
        val far = listOf(item(1, "The Movie", "2021"))
        assertNull(bestTmdbTitleMatch("The Movie", "2024", MediaType.MOVIE, far))
    }

    @Test
    fun titleWithBracketedYearAndPunctuationStillMatches() {
        val candidates = listOf(item(9, "Spider-Man", "2024"))
        assertEquals(
            9,
            bestTmdbTitleMatch("Spider Man (2024)", "2024", MediaType.MOVIE, candidates)?.tmdbId
        )
    }

    @Test
    fun wrongTitleOrTypeReturnsNull() {
        val candidates = listOf(item(1, "The Movie", "2024", MediaType.TV))
        assertNull(bestTmdbTitleMatch("The Movie", "2024", MediaType.MOVIE, candidates))
        assertNull(bestTmdbTitleMatch("Other Movie", "2024", MediaType.TV, candidates))
    }

    @Test
    fun missingAddonYearFallsBackToExactTitleOnly() {
        val candidates = listOf(item(5, "The Movie", "2020"), item(6, "Not It", "2024"))
        assertEquals(5, bestTmdbTitleMatch("The Movie", null, MediaType.MOVIE, candidates)?.tmdbId)
    }
}
