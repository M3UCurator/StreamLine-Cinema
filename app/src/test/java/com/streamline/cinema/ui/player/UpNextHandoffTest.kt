package com.streamline.cinema.ui.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpNextHandoffTest {

    @Test
    fun armsPlayheadOfferOnlyWhenReadyWithSlot() {
        assertTrue(shouldArmPlayheadOffer(true, false, true))
        assertFalse(shouldArmPlayheadOffer(false, false, true))
        assertFalse(shouldArmPlayheadOffer(true, true, true))
        assertFalse(shouldArmPlayheadOffer(true, false, false))
    }

    @Test
    fun proceedsWallClockHandoffOnlyWhenNotExitedOrBusy() {
        assertTrue(shouldProceedWallClockHandoff(false, false))
        assertFalse(shouldProceedWallClockHandoff(true, false))
        assertFalse(shouldProceedWallClockHandoff(false, true))
    }
}
