package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

/**
 * Ordering used by the Playing Today row and the More Like This rail:
 * titles from the current year first, then newest release / first-air date,
 * then the input order (TMDB popularity) for equal dates.
 */
class CurrentYearOrderTest {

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
    fun playingTodayCurrentYearFirstThenNewestThenPopularity() {
        // Input order is TMDB popularity order: a last-year show is most popular.
        val input = listOf(
            show(1, "$lastYear-11-02"),
            show(2, "$year-03-10"),
            show(3, "$year-09-01"),
            show(4, "$year-09-01"),
            show(5, "$older-01-05")
        )

        val ordered = input.sortedByCurrentYearThenNewest()

        // Current year first, newest first-air date first. Shows 3 and 4 share a
        // date, so they keep their popularity order (3 before 4).
        assertEquals(listOf(3, 4, 2, 1, 5), ordered.map { it.tmdbId })
    }

    @Test
    fun moreLikeThisMoviesCurrentYearFirstAndUndatedLast() {
        val input = listOf(
            movie(1, "$lastYear-12-20"),
            movie(2, null),
            movie(3, "$year-01-15"),
            movie(4, "$older-07-04"),
            movie(5, "$year-06-30")
        )

        val ordered = input.sortedByCurrentYearThenNewest()

        assertEquals(listOf(5, 3, 1, 4, 2), ordered.map { it.tmdbId })
    }

    @Test
    fun nonCurrentYearShowsStayInNewestFirstOrder() {
        val input = listOf(
            show(1, "$older-05-01"),
            show(2, "$lastYear-02-02"),
            show(3, "$lastYear-10-10"),
            show(4, "$older-12-31")
        )

        val ordered = input.sortedByCurrentYearThenNewest()

        assertEquals(listOf(3, 2, 4, 1), ordered.map { it.tmdbId })
    }
}
