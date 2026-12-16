package com.streamline.cinema.data

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deferred 404 filtering: search and discovery never probe every title. A title
 * is marked gone only when its own detail request answers 404/410, and the
 * local filter then drops it from later lists for the rest of the session.
 */
class TmdbAvailabilityTest {

    private fun item(id: Int, type: MediaType = MediaType.MOVIE) = CatalogItem(
        tmdbId = id,
        type = type,
        title = "Title $id"
    )

    @Test
    fun goneErrorMatchesOnlyMissingTitleResponses() {
        assertTrue(UnavailableTitles.isGoneError(IOException("TMDB HTTP 404: Not found")))
        assertTrue(UnavailableTitles.isGoneError(IOException("TMDB HTTP 410: Gone")))
        assertFalse(UnavailableTitles.isGoneError(IOException("TMDB HTTP 500: Server error")))
        assertFalse(UnavailableTitles.isGoneError(IOException("TMDB HTTP 429: Too many requests")))
        assertFalse(UnavailableTitles.isGoneError(IOException("request timed out")))
        assertFalse(UnavailableTitles.isGoneError(IOException()))
    }

    @Test
    fun filterDropsOnlyMarkedTitlesAndKeepsOrder() {
        val cache = UnavailableTitles()
        val items = listOf(item(1), item(2), item(3))
        cache.mark(MediaType.MOVIE, 2)

        assertEquals(listOf(1, 3), cache.filter(items).map { it.tmdbId })
        assertTrue(cache.isUnavailable(MediaType.MOVIE, 2))
        assertFalse(cache.isUnavailable(MediaType.MOVIE, 1))
    }

    @Test
    fun movieAndShowWithTheSameNumericIdAreSeparate() {
        val cache = UnavailableTitles()
        cache.mark(MediaType.MOVIE, 42)

        assertTrue(cache.isUnavailable(MediaType.MOVIE, 42))
        assertFalse(cache.isUnavailable(MediaType.TV, 42))
        assertEquals(
            listOf(MediaType.TV),
            cache.filter(listOf(item(42, MediaType.MOVIE), item(42, MediaType.TV))).map { it.type }
        )
    }

    @Test
    fun clearRestoresATitleThatLaterLoads() {
        val cache = UnavailableTitles()
        val items = listOf(item(7))
        cache.mark(MediaType.MOVIE, 7)
        assertTrue(cache.filter(items).isEmpty())

        cache.clear(MediaType.MOVIE, 7)

        assertEquals(items, cache.filter(items))
    }

    @Test
    fun cacheLimitEvictsOldMarksInsteadOfGrowingForever() {
        val cache = UnavailableTitles(limit = 2)
        cache.mark(MediaType.MOVIE, 1)
        cache.mark(MediaType.MOVIE, 2)
        cache.mark(MediaType.MOVIE, 3)

        assertFalse(cache.isUnavailable(MediaType.MOVIE, 1))
        assertFalse(cache.isUnavailable(MediaType.MOVIE, 2))
        assertTrue(cache.isUnavailable(MediaType.MOVIE, 3))
    }
}
