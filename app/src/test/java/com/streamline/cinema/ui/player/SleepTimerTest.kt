package com.streamline.cinema.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {

    @Test
    fun vodOptionsExcludeEndOfProgramme() {
        assertEquals(listOf("Off", "15", "30", "45", "60", "90"), SleepTimer.options(false))
    }

    @Test
    fun liveOptionsIncludeEndOfProgramme() {
        assertEquals(
            listOf("Off", "15", "30", "45", "60", "90", "End of programme"),
            SleepTimer.options(true)
        )
    }

    @Test
    fun cyclesThroughChoicesAndSkipsUnavailableEndOfProgramme() {
        assertEquals("15", SleepTimer.cycle("Off", false, 0L))
        assertEquals("Off", SleepTimer.cycle("90", false, 0L))
        // End of programme is skipped when there is no stop time.
        assertEquals("Off", SleepTimer.cycle("90", true, 0L))
        // End of programme is used when a stop time exists.
        assertEquals("End of programme", SleepTimer.cycle("90", true, 1000L))
        assertEquals("Off", SleepTimer.cycle("End of programme", true, 1000L))
    }

    @Test
    fun deadlineForMinutesUsesElapsedClock() {
        assertEquals(0L, SleepTimer.deadlineFor("Off", 1000L, 2000L, 0L))
        assertEquals(1000L + 15 * 60_000L, SleepTimer.deadlineFor("15", 1000L, 2000L, 0L))
        assertEquals(0L, SleepTimer.deadlineFor("bad", 1000L, 2000L, 0L))
    }

    @Test
    fun deadlineForEndOfProgrammeUsesProgrammeStop() {
        // Future programme: delta from epoch time added to elapsed time.
        assertEquals(1000L + 5000L, SleepTimer.deadlineFor("End of programme", 1000L, 2000L, 7000L))
        // Past or current programme: no timer.
        assertEquals(0L, SleepTimer.deadlineFor("End of programme", 1000L, 2000L, 2000L))
        assertEquals(0L, SleepTimer.deadlineFor("End of programme", 1000L, 2000L, 0L))
    }

    @Test
    fun labelFormatsChoices() {
        assertEquals("Off", SleepTimer.label("Off"))
        assertEquals("End of programme", SleepTimer.label("End of programme"))
        assertEquals("30 min", SleepTimer.label("30"))
    }

    @Test
    fun expiredOnlyWhenDeadlinePassed() {
        assertFalse(SleepTimer.isExpired(0L, 1000L))
        assertFalse(SleepTimer.isExpired(2000L, 1000L))
        assertTrue(SleepTimer.isExpired(2000L, 2000L))
        assertTrue(SleepTimer.isExpired(2000L, 3000L))
    }
}