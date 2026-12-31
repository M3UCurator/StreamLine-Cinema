package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

/**
 * Merging of TMDB's movie and TV results for one provider: both types are
 * combined, duplicate keys are dropped, then current-year titles lead and the
 * newest date comes first inside each year band.
 */
class ProviderTitleMergeTest {

    private val year = Calendar.getInstance().get(Calendar.YEAR).toString()
    private val lastYear = (year.toInt() - 1).toString()
    private val older = (year.toInt() - 2).toString()

    private fun show(id: Int, date: String?) = CatalogItem(
        tmdbId = id,
        type = MediaType.TV,
        title = "Show $id",
        releaseDate = date,
        year = date?.take(4)
    )

    private fun movie(id: Int, date: String?) = CatalogItem(
        tmdbId = id,
        type = MediaType.MOVIE,
        title = "Movie $id",
        releaseDate = date,
        year = date?.take(4)
    )

    @Test
    fun moviesAndShowsAreCombinedCurrentYearFirstThenNewest() {
        val movies = listOf(
            movie(1, "$lastYear-12-20"),
            movie(2, "$year-02-14"),
            movie(3, "$older-07-04")
        )
        val shows = listOf(
            show(4, "$year-09-01"),
            show(5, "$lastYear-11-02"),
            show(6, "$year-05-10"),
            show(7, "$older-01-05")
        )

        val merged = mergeProviderTitles(movies, shows)

        // Both types are present; current year first, newest date first inside it.
        assertEquals(listOf(4, 6, 2, 1, 5, 3, 7), merged.map { it.tmdbId })
    }

    @Test
    fun duplicateKeysAreRemovedAndFirstCopyWins() {
        val movies = listOf(
            movie(10, "$year-03-01"),
            movie(10, "$lastYear-01-01"),
            movie(11, "$lastYear-08-08")
        )
        val shows = listOf(
            show(10, "$older-12-12"),
            show(12, "$older-04-04")
        )

        val merged = mergeProviderTitles(movies, shows)

        // A movie and a show with the same TMDB id are different keys and both stay.
        // The repeated movie-10 keeps its first copy (current year, March), so it
        // stays above movie-11; the duplicate's older date is ignored.
        assertEquals(
            listOf("movie-10", "movie-11", "tv-10", "tv-12"),
            merged.map { it.key }
        )
        assertEquals("$year-03-01", merged.first().releaseDate)
    }

    @Test
    fun equalDatesKeepInputOrderWithMoviesBeforeShows() {
        val movies = listOf(
            movie(1, "$year-06-01"),
            movie(2, "$year-06-01")
        )
        val shows = listOf(
            show(3, "$year-06-01"),
            show(4, "$year-06-01")
        )

        val merged = mergeProviderTitles(movies, shows)

        assertEquals(listOf(1, 2, 3, 4), merged.map { it.tmdbId })
    }
}
