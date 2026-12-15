package com.streamline.cinema.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResumeOfferTest {

    private fun offer(positionMs: Long, durationMs: Long = 3_600_000L, isLive: Boolean = false) =
        resumeOfferPositionMs(positionMs, durationMs, isLive)

    @Test
    fun aUsefulPausedSpotIsOfferedAsIs() {
        assertEquals(42 * 60_000L + 17_000L, offer(42 * 60_000L + 17_000L))
    }

    @Test
    fun theFirstSecondIsNotAnOffer() {
        assertNull(offer(0L))
        assertNull(offer(1_000L))
        assertNull(offer(RESUME_OFFER_MIN_MS - 1L))
    }

    @Test
    fun theOfferStartsAtTheMinimum() {
        assertEquals(RESUME_OFFER_MIN_MS, offer(RESUME_OFFER_MIN_MS))
    }

    @Test
    fun liveHasNoSpotToReturnTo() {
        assertNull(offer(600_000L, durationMs = 0L, isLive = true))
    }

    @Test
    fun anUnknownDurationStillOffers() {
        assertEquals(120_000L, offer(120_000L, durationMs = 0L))
    }

    @Test
    fun theClosingSecondsAreNotOffered() {
        val duration = 3_600_000L
        assertNull(offer(duration - RESUME_OFFER_END_MARGIN_MS, durationMs = duration))
        assertNull(offer(duration - 1_000L, durationMs = duration))
        assertNull(offer(duration + 5_000L, durationMs = duration))
    }

    @Test
    fun theLastOfferSitsJustBeforeTheEndMargin() {
        val duration = 3_600_000L
        assertEquals(
            duration - RESUME_OFFER_END_MARGIN_MS - 1L,
            offer(duration - RESUME_OFFER_END_MARGIN_MS - 1L, durationMs = duration)
        )
    }

    @Test
    fun aShortTitleShorterThanTheMinimumIsNeverOffered() {
        assertNull(offer(10_000L, durationMs = 12_000L))
    }
}
