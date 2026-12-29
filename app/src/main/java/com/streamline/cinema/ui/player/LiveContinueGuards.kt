package com.streamline.cinema.ui.player

/** Pure guards for the continue-live flow so they can be unit tested. */
internal fun shouldSaveLiveContinue(isLive: Boolean, liveIndex: Int, tunedIndex: Int): Boolean =
    isLive && liveIndex == tunedIndex

internal fun shouldWaitForLiveRefresh(loading: Boolean, nowMs: Long, deadlineMs: Long): Boolean =
    loading && nowMs < deadlineMs

internal fun liveContinueResumePosition(savedAtMs: Long, nowMs: Long, positionMs: Long): Long =
    if (savedAtMs > 0 && nowMs - savedAtMs <= 5 * 60 * 1000) positionMs else -1L

/** Kids profiles may continue only a channel a parent approved. */
internal fun liveContinueAllowed(isKids: Boolean, approved: Set<String>, channelKey: String): Boolean =
    !isKids || channelKey in approved
