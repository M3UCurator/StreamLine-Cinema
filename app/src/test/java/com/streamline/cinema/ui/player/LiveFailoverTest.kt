package com.streamline.cinema.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveFailoverTest {

    @Test
    fun liveNeverShowsTryNextSourceButton() {
        assertFalse(errorPanelHasNextSource(isLive = true, nextFailoverAvailable = true))
        assertFalse(errorPanelHasNextSource(isLive = true, nextFailoverAvailable = false))
    }

    @Test
    fun vodShowsTryNextSourceOnlyWhenAnotherSourceExists() {
        assertTrue(errorPanelHasNextSource(isLive = false, nextFailoverAvailable = true))
        assertFalse(errorPanelHasNextSource(isLive = false, nextFailoverAvailable = false))
    }


    @Test
    fun allSourcesFailedNoteNullForSingleSource() {
        assertNull(allSourcesFailedNote(1))
        assertEquals("All 3 sources failed", allSourcesFailedNote(3))
    }

    @Test
    fun liveFailoverDelayIs400Ms() {
        assertEquals(400L, LIVE_FAILOVER_DELAY_MS)
    }
}