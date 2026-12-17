package com.streamline.cinema.ui.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveEdgePolicyTest {

    @Test
    fun cushionAndSpeedRangeArePractical() {
        assertTrue(LIVE_TARGET_OFFSET_MS >= 4_000L)
        assertTrue(LIVE_TARGET_OFFSET_MS > LIVE_MIN_OFFSET_MS)
        assertTrue(LIVE_MAX_OFFSET_MS > LIVE_TARGET_OFFSET_MS)
        assertTrue(LIVE_MIN_PLAYBACK_SPEED >= 0.97f)
        assertTrue(LIVE_MAX_PLAYBACK_SPEED <= 1.03f)
        assertTrue(LIVE_JUMP_DRIFT_MS >= LIVE_MAX_OFFSET_MS)
    }

    @Test
    fun smallDriftUsesSpeedCorrectionAndLargeDriftJumps() {
        assertFalse(shouldJumpToLive(0L))
        assertFalse(shouldJumpToLive(LIVE_JUMP_DRIFT_MS - 1L))
        assertTrue(shouldJumpToLive(LIVE_JUMP_DRIFT_MS))
        assertTrue(shouldJumpToLive(0L, userRequested = true))
    }
}
