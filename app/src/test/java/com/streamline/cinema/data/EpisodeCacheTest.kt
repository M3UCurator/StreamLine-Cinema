package com.streamline.cinema.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeCacheTest {
    private fun episode(
        number: Int,
        airDate: String? = null,
        titled: Boolean = true
    ) = Episode(
        number = number,
        title = if (titled) "Episode $number title" else "Episode $number",
        stillUrl = if (titled) "https://image.example/$number.jpg" else null,
        airDate = airDate
    )

    @Test
    fun completeSeasonStaysFresh() {
        val season = Season(
            number = 1,
            episodeCount = 2,
            episodes = listOf(episode(1, "2026-12-01"), episode(2, "2026-12-08"))
        )
        assertTrue(season.episodesAreFresh("2026-12-29"))
    }

    @Test
    fun missingEpisodeWithinAWeekStaysFresh() {
        val season = Season(
            number = 1,
            episodeCount = 10,
            episodes = (1..5).map { episode(it, "2026-12-${20 + it}") }
        )
        // Last cached episode aired 2026-12-25, four days ago.
        assertTrue(season.episodesAreFresh("2026-12-29"))
    }

    @Test
    fun missingEpisodeAfterAWeekIsStale() {
        val season = Season(
            number = 1,
            episodeCount = 10,
            episodes = (1..5).map { episode(it, "2026-12-${15 + it}") }
        )
        // Last cached episode aired 2026-12-20, nine days ago.
        assertFalse(season.episodesAreFresh("2026-12-29"))
    }

    @Test
    fun newlyAiredEpisodeWithoutDetailsIsStale() {
        val season = Season(
            number = 1,
            episodeCount = 2,
            episodes = listOf(
                episode(1, "2026-12-01"),
                episode(2, "2026-12-28", titled = false)
            )
        )
        assertFalse(season.episodesAreFresh("2026-12-29"))
    }

    @Test
    fun oldEpisodeWithoutDetailsStaysFreshToAvoidRefetchLoops() {
        val season = Season(
            number = 1,
            episodeCount = 2,
            episodes = listOf(
                episode(1, "2026-12-01"),
                episode(2, "2026-12-08", titled = false)
            )
        )
        assertTrue(season.episodesAreFresh("2026-12-29"))
    }

    @Test
    fun emptyOrDetailLessCacheIsStale() {
        assertFalse(Season(1, episodeCount = 3).episodesAreFresh("2026-12-29"))
        val noDetails = Season(
            number = 1,
            episodeCount = 1,
            episodes = listOf(episode(1, "2026-12-01", titled = false))
        )
        assertFalse(noDetails.episodesAreFresh("2026-12-29"))
    }
}
