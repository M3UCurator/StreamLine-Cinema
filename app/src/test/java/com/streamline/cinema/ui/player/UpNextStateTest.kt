package com.streamline.cinema.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpNextStateTest {

    private val episodeDuration = 40 * 60_000L

    @Test
    fun invalidOrLiveDurationsStayHidden() {
        assertFalse(calculateUpNextState(10_000L, 0L).isVisible)
        assertFalse(calculateUpNextState(0L, 0L).isVisible)
        assertFalse(calculateUpNextState(5_000L, -1_000L).isVisible)
        assertFalse(calculateUpNextState(0L, Long.MIN_VALUE).isVisible)
        assertFalse(calculateUpNextState(1_000L, Long.MIN_VALUE + 1).isVisible)
    }

    @Test
    fun defaultStateIsHidden() {
        val state = UpNextState()
        assertFalse(state.isVisible)
        assertEquals(0, state.remainingSeconds)
        assertEquals(0f, state.progress, 0.0001f)
    }

    @Test
    fun explicitCreditsStartStartsTheOffer() {
        val creditsStart = episodeDuration - 60_000L
        val before = calculateUpNextState(
            currentPositionMs = creditsStart - 1L,
            durationMs = episodeDuration,
            creditsStartMs = creditsStart
        )
        assertFalse(before.isVisible)
        assertEquals(0f, before.progress, 0.0001f)

        val atStart = calculateUpNextState(
            currentPositionMs = creditsStart,
            durationMs = episodeDuration,
            creditsStartMs = creditsStart
        )
        assertTrue(atStart.isVisible)
        assertEquals(30, atStart.remainingSeconds)
        assertEquals(0f, atStart.progress, 0.0001f)
    }

    @Test
    fun explicitCreditsStartWithinLastTwentySecondsDrivesProgress() {
        val duration = 20 * 60_000L
        val creditsStart = duration - 20_000L

        val start = calculateUpNextState(creditsStart, duration, creditsStartMs = creditsStart)
        assertEquals(20, start.remainingSeconds)
        assertEquals(0f, start.progress, 0.0001f)

        val half = calculateUpNextState(creditsStart + 10_000L, duration, creditsStartMs = creditsStart)
        assertEquals(10, half.remainingSeconds)
        assertEquals(0.5f, half.progress, 0.0001f)
    }

    @Test
    fun episodeFallbackStartsInTheFinalThirtySeconds() {
        val before = calculateUpNextState(episodeDuration - 30_001L, episodeDuration)
        assertFalse(before.isVisible)

        val start = calculateUpNextState(episodeDuration - 30_000L, episodeDuration)
        assertTrue(start.isVisible)
        assertEquals(30, start.remainingSeconds)
        assertEquals(0f, start.progress, 0.0001f)

        val middle = calculateUpNextState(episodeDuration - 15_000L, episodeDuration)
        assertEquals(15, middle.remainingSeconds)
        assertEquals(0.5f, middle.progress, 0.0001f)
    }

    @Test
    fun movieFallbackStartsInTheFinalSixtySeconds() {
        val movieDuration = 2 * 60 * 60_000L
        val before = calculateUpNextState(movieDuration - 60_001L, movieDuration, isMovie = true)
        assertFalse(before.isVisible)

        val start = calculateUpNextState(movieDuration - 60_000L, movieDuration, isMovie = true)
        assertTrue(start.isVisible)
        assertEquals(60, start.remainingSeconds)
        assertEquals(0f, start.progress, 0.0001f)

        val middle = calculateUpNextState(movieDuration - 30_000L, movieDuration, isMovie = true)
        assertEquals(30, middle.remainingSeconds)
        assertEquals(0.5f, middle.progress, 0.0001f)
    }

    @Test
    fun shortVideosDoNotUseTheFallbackWindow() {
        assertFalse(calculateUpNextState(170_000L, 180_000L).isVisible)
        assertFalse(calculateUpNextState(175_000L, 180_000L, isMovie = true).isVisible)
        assertFalse(calculateUpNextState(50_000L, 179_000L).isVisible)
    }

    @Test
    fun explicitCreditsStartOutsideTheLastFiveMinutesFallsBack() {
        val tooEarly = 100_000L
        val beforeFallback = calculateUpNextState(
            currentPositionMs = tooEarly,
            durationMs = episodeDuration,
            creditsStartMs = tooEarly
        )
        assertFalse(beforeFallback.isVisible)

        val fallback = calculateUpNextState(
            currentPositionMs = episodeDuration - 30_000L,
            durationMs = episodeDuration,
            creditsStartMs = tooEarly
        )
        assertTrue(fallback.isVisible)
        assertEquals(30, fallback.remainingSeconds)
    }

    @Test
    fun countdownIsClampedToTheThirtySecondEpisodeWindow() {
        // Credits begin two minutes before the end; the countdown never shows
        // more than thirty seconds.
        val creditsStart = episodeDuration - 120_000L
        val state = calculateUpNextState(
            currentPositionMs = creditsStart,
            durationMs = episodeDuration,
            creditsStartMs = creditsStart
        )
        assertTrue(state.isVisible)
        assertEquals(30, state.remainingSeconds)
        assertEquals(0f, state.progress, 0.0001f)

        val stillClamped = calculateUpNextState(
            currentPositionMs = episodeDuration - 60_000L,
            durationMs = episodeDuration,
            creditsStartMs = creditsStart
        )
        assertEquals(30, stillClamped.remainingSeconds)
        assertTrue(stillClamped.progress in 0f..1f)
    }

    @Test
    fun countdownIsClampedToTheSixtySecondMovieWindow() {
        val movieDuration = 2 * 60 * 60_000L
        val creditsStart = movieDuration - 180_000L
        val state = calculateUpNextState(
            currentPositionMs = creditsStart,
            durationMs = movieDuration,
            creditsStartMs = creditsStart,
            isMovie = true
        )
        assertTrue(state.isVisible)
        assertEquals(60, state.remainingSeconds)
    }

    @Test
    fun remainingSecondsRoundsUpAndNeverGoesNegative() {
        val duration = 20 * 60_000L
        val creditsStart = duration - 20_000L

        val oneMsLeft = calculateUpNextState(duration - 1_001L, duration, creditsStartMs = creditsStart)
        assertEquals(2, oneMsLeft.remainingSeconds)
        assertTrue(oneMsLeft.isVisible)

        val oneMs = calculateUpNextState(duration - 1L, duration, creditsStartMs = creditsStart)
        assertEquals(1, oneMs.remainingSeconds)
        assertTrue(oneMs.isVisible)

        val ended = calculateUpNextState(duration, duration, creditsStartMs = creditsStart)
        assertFalse(ended.isVisible)
        assertEquals(0, ended.remainingSeconds)

        val pastEnd = calculateUpNextState(duration + 5_000L, duration, creditsStartMs = creditsStart)
        assertFalse(pastEnd.isVisible)
        assertEquals(0, pastEnd.remainingSeconds)
    }

    @Test
    fun progressStaysWithinBoundsAcrossTheWindow() {
        val duration = 20 * 60_000L
        val creditsStart = duration - 20_000L
        val positions = listOf(
            0L,
            creditsStart - 1L,
            creditsStart,
            creditsStart + 5_000L,
            creditsStart + 10_000L,
            creditsStart + 15_000L,
            duration - 1L,
            duration,
            duration + 10_000L
        )
        positions.forEach { position ->
            val state = calculateUpNextState(position, duration, creditsStartMs = creditsStart)
            assertTrue("progress out of bounds at $position: ${state.progress}", state.progress in 0f..1f)
        }

        val before = calculateUpNextState(creditsStart - 1L, duration, creditsStartMs = creditsStart)
        assertEquals(0f, before.progress, 0.0001f)

        val quarter = calculateUpNextState(creditsStart + 5_000L, duration, creditsStartMs = creditsStart)
        assertEquals(0.25f, quarter.progress, 0.0001f)

        val threeQuarters = calculateUpNextState(creditsStart + 15_000L, duration, creditsStartMs = creditsStart)
        assertEquals(0.75f, threeQuarters.progress, 0.0001f)

        val ended = calculateUpNextState(duration, duration, creditsStartMs = creditsStart)
        assertEquals(1f, ended.progress, 0.0001f)
    }

    @Test
    fun dismissedOfferStaysHidden() {
        val creditsStart = episodeDuration - 20_000L
        val dismissed = calculateUpNextState(
            currentPositionMs = creditsStart + 10_000L,
            durationMs = episodeDuration,
            creditsStartMs = creditsStart,
            isDismissed = true
        )
        assertFalse(dismissed.isVisible)
        assertEquals(0, dismissed.remainingSeconds)
        assertEquals(0f, dismissed.progress, 0.0001f)

        val movieDismissed = calculateUpNextState(
            currentPositionMs = 7_170_000L,
            durationMs = 7_200_000L,
            isMovie = true,
            isDismissed = true
        )
        assertFalse(movieDismissed.isVisible)
    }
}
