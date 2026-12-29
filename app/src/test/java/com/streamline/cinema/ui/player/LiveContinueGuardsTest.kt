package com.streamline.cinema.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveContinueGuardsTest {

    @Test
    fun savesOnlyAfterSuccessfulTune() {
        assertTrue(shouldSaveLiveContinue(true, 2, 2))
        assertFalse(shouldSaveLiveContinue(true, 2, 1))
        assertFalse(shouldSaveLiveContinue(false, 2, 2))
    }

    @Test
    fun waitsOnlyWhileLoadingBeforeDeadline() {
        assertTrue(shouldWaitForLiveRefresh(true, 100L, 200L))
        assertFalse(shouldWaitForLiveRefresh(false, 100L, 200L))
        assertFalse(shouldWaitForLiveRefresh(true, 200L, 200L))
    }

    @Test
    fun resumesWithinFiveMinutes() {
        val now = 1_000_000L
        assertEquals(1234L, liveContinueResumePosition(now - 60_000, now, 1234L))
    }

    @Test
    fun startsFreshAfterFiveMinutes() {
        val now = 1_000_000L
        assertEquals(-1L, liveContinueResumePosition(now - 6 * 60 * 1000, now, 1234L))
    }

    @Test
    fun kidsProfileCanContinueOnlyApprovedChannels() {
        assertTrue(liveContinueAllowed(false, emptySet(), "adult-channel"))
        assertTrue(liveContinueAllowed(true, setOf("kids-channel"), "kids-channel"))
        assertFalse(liveContinueAllowed(true, setOf("kids-channel"), "adult-channel"))
        assertFalse(liveContinueAllowed(true, emptySet(), "adult-channel"))
    }
}
