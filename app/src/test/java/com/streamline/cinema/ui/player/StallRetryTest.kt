package com.streamline.cinema.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StallRetryTest {

    @Test
    fun liveStaysInPlaceAtTheLiveEdge() {
        val plan = stallRetryPlan(isLive = true, positionMs = 600_000L)
        assertEquals(StallRetryMode.LIVE_EDGE_IN_PLACE, plan.mode)
        assertNull(plan.resumePositionMs)
    }

    @Test
    fun liveAtTheStartStillStaysInPlace() {
        val plan = stallRetryPlan(isLive = true, positionMs = 0L)
        assertEquals(StallRetryMode.LIVE_EDGE_IN_PLACE, plan.mode)
        assertNull(plan.resumePositionMs)
    }

    @Test
    fun nativeLiveStopsAndReloadsInsteadOfSeekingInPlace() {
        val plan = stallRetryPlan(
            isLive = true,
            positionMs = 600_000L,
            isNativeEngine = true
        )
        assertEquals(StallRetryMode.LIVE_RELOAD, plan.mode)
        assertNull(plan.resumePositionMs)
    }

    @Test
    fun vodStopsAndResumesAtTheSavedPlayhead() {
        val plan = stallRetryPlan(isLive = false, positionMs = 123_456L)
        assertEquals(StallRetryMode.STOP_AND_RESUME, plan.mode)
        assertEquals(123_456L, plan.resumePositionMs)
    }

    @Test
    fun vodNearTheStartDoesNotSeekBack() {
        assertEquals(null, stallRetryPlan(isLive = false, positionMs = 4_999L).resumePositionMs)
        assertEquals(null, stallRetryPlan(isLive = false, positionMs = STALL_RESUME_MIN_MS).resumePositionMs)
        val justPast = stallRetryPlan(isLive = false, positionMs = STALL_RESUME_MIN_MS + 1)
        assertEquals(StallRetryMode.STOP_AND_RESUME, justPast.mode)
        assertEquals(STALL_RESUME_MIN_MS + 1, justPast.resumePositionMs)
    }
}
