package com.streamline.cinema.ui

import com.streamline.cinema.data.MediaType
import com.streamline.cinema.data.WatchProgress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumeConfirmTest {

    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L

    private fun progress(
        positionMs: Long = 20 * 60_000L,
        durationMs: Long = hour,
        updatedAt: Long = now - 60_000L
    ) = WatchProgress(
        playbackKey = "movie-1",
        itemKey = "movie-1",
        tmdbId = 1,
        type = MediaType.MOVIE,
        title = "Test",
        posterUrl = null,
        positionMs = positionMs,
        durationMs = durationMs,
        updatedAt = updatedAt
    )

    @Test
    fun noSavedProgressNeedsNoConfirmation() {
        assertFalse(shouldConfirmResume(null, now))
    }

    @Test
    fun aRecentMidTitleSaveResumesDirectly() {
        assertFalse(shouldConfirmResume(progress(), now))
    }

    @Test
    fun aSaveOlderThanTheStaleWindowNeedsConfirmation() {
        val old = progress(updatedAt = now - RESUME_STALE_AFTER_MS)
        assertTrue(shouldConfirmResume(old, now))
    }

    @Test
    fun aSaveJustBeforeTheStaleWindowResumesDirectly() {
        val fresh = progress(updatedAt = now - RESUME_STALE_AFTER_MS + 1L)
        assertFalse(shouldConfirmResume(fresh, now))
    }

    @Test
    fun aStampWithoutATimeCountsAsStale() {
        val unknown = progress(updatedAt = 0L)
        assertTrue(shouldConfirmResume(unknown, now))
    }

    @Test
    fun aTinySavedSpotDoesNotPromptEvenWhenStale() {
        val tiny = progress(positionMs = RESUME_CONFIRM_MIN_POSITION_MS, updatedAt = 0L)
        assertFalse(shouldConfirmResume(tiny, now))
    }

    @Test
    fun aSaveInsideTheLastFiveMinutesNeedsConfirmation() {
        val nearEnd = progress(positionMs = hour - RESUME_NEAR_END_MARGIN_MS)
        assertTrue(shouldConfirmResume(nearEnd, now))
    }

    @Test
    fun aSaveJustBeforeTheLastFiveMinutesResumesDirectly() {
        val before = progress(positionMs = hour - RESUME_NEAR_END_MARGIN_MS - 1L)
        assertFalse(shouldConfirmResume(before, now))
    }

    @Test
    fun aSavePastTheNearEndFractionNeedsConfirmation() {
        val longTitle = progress(
            positionMs = (2 * hour * RESUME_NEAR_END_FRACTION).toLong(),
            durationMs = 2 * hour
        )
        assertTrue(shouldConfirmResume(longTitle, now))
    }

    @Test
    fun aStaleSaveWithoutADurationStillNeedsConfirmation() {
        val unknownDuration = progress(durationMs = 0L, updatedAt = 0L)
        assertTrue(shouldConfirmResume(unknownDuration, now))
    }

    @Test
    fun aRecentSaveWithoutADurationResumesDirectly() {
        val unknownDuration = progress(durationMs = 0L)
        assertFalse(shouldConfirmResume(unknownDuration, now))
    }
}
