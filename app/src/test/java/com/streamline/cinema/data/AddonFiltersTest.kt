package com.streamline.cinema.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonFiltersTest {

    @Test
    fun blankGenreMatchesEveryTitle() {
        assertTrue(AddonFilters.genreMatches(listOf("Drama"), "", MediaType.MOVIE))
        assertTrue(AddonFilters.genreMatches(emptyList(), "", MediaType.TV))
    }

    @Test
    fun movieGenreLabelMatchesItemGenreName() {
        assertTrue(AddonFilters.genreMatches(listOf("Action"), "Action", MediaType.MOVIE))
        assertTrue(AddonFilters.genreMatches(listOf("Science Fiction"), "Sci-Fi", MediaType.MOVIE))
        assertTrue(AddonFilters.genreMatches(listOf("War"), "War", MediaType.MOVIE))
    }

    @Test
    fun tvGenreLabelMatchesTvGenreNames() {
        assertTrue(AddonFilters.genreMatches(listOf("Action & Adventure"), "Action", MediaType.TV))
        assertTrue(AddonFilters.genreMatches(listOf("Sci-Fi & Fantasy"), "Sci-Fi", MediaType.TV))
        assertTrue(AddonFilters.genreMatches(listOf("War & Politics"), "War", MediaType.TV))
    }

    @Test
    fun wildcardGenreMatchesTheChipLabelItself() {
        assertTrue(AddonFilters.genreMatches(listOf("Biography"), "Biography", MediaType.TV))
        assertTrue(AddonFilters.genreMatches(listOf("Drama", "Comedy"), "comedy", MediaType.MOVIE))
    }

    @Test
    fun genreMustMatchTheItemsType() {
        assertFalse(AddonFilters.genreMatches(listOf("Action & Adventure"), "Action", MediaType.MOVIE))
        assertFalse(AddonFilters.genreMatches(listOf("Science Fiction"), "Action", MediaType.MOVIE))
        assertFalse(AddonFilters.genreMatches(emptyList(), "Drama", MediaType.TV))
    }

    @Test
    fun blankYearMatchesEveryTitle() {
        assertTrue(AddonFilters.yearMatches("2024", ""))
        assertTrue(AddonFilters.yearMatches(null, ""))
    }

    @Test
    fun yearMatchesTheReleaseYear() {
        assertTrue(AddonFilters.yearMatches("2024", "2024"))
        assertTrue(AddonFilters.yearMatches("2024-05-01", "2024"))
        assertFalse(AddonFilters.yearMatches("2023", "2024"))
        assertFalse(AddonFilters.yearMatches(null, "2024"))
    }
}
