package com.streamline.cinema.ui.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressSaveThrottleTest {

    @Test
    fun firstSaveIsAllowed() {
        var now = 0L
        val throttle = ProgressSaveThrottle(minIntervalMs = 2_000L, clock = { now })
        assertTrue(throttle.shouldSave())
    }

    @Test
    fun secondSaveWithinIntervalIsSkipped() {
        var now = 0L
        val throttle = ProgressSaveThrottle(minIntervalMs = 2_000L, clock = { now })
        assertTrue(throttle.shouldSave())
        now = 1_000L
        assertFalse(throttle.shouldSave())
    }

    @Test
    fun saveAfterIntervalIsAllowed() {
        var now = 0L
        val throttle = ProgressSaveThrottle(minIntervalMs = 2_000L, clock = { now })
        assertTrue(throttle.shouldSave())
        now = 2_000L
        assertTrue(throttle.shouldSave())
    }

    @Test
    fun forcedSaveBypassesInterval() {
        var now = 0L
        val throttle = ProgressSaveThrottle(minIntervalMs = 2_000L, clock = { now })
        assertTrue(throttle.shouldSave())
        now = 100L
        assertTrue(throttle.shouldSave(force = true))
    }

    @Test
    fun resetAllowsImmediateSave() {
        var now = 0L
        val throttle = ProgressSaveThrottle(minIntervalMs = 2_000L, clock = { now })
        assertTrue(throttle.shouldSave())
        now = 100L
        throttle.reset()
        assertTrue(throttle.shouldSave())
    }
}
