package com.streamline.cinema

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CinemaActivityExitTest {
    @Test
    fun clearsOnlyWhenLastActivityExits() {
        assertTrue(CinemaActivity.shouldClearCache(0, true))
        assertFalse(CinemaActivity.shouldClearCache(1, true))
        assertFalse(CinemaActivity.shouldClearCache(0, false))
        assertFalse(CinemaActivity.shouldClearCache(2, false))
    }
}