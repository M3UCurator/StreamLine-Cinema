package com.streamline.cinema.ui.player

/** Pure guards for the continue-live flow so they can be unit tested. */
internal fun shouldSaveLiveContinue(isLive: Boolean, liveIndex: Int, tunedIndex: Int): Boolean =
    isLive && liveIndex == tunedIndex

internal fun shouldWaitForLiveRefresh(loading: Boolean, nowMs: Long, deadlineMs: Long): Boolean =
    loading && nowMs < deadlineMs
