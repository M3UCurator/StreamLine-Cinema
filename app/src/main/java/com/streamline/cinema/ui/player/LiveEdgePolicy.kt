package com.streamline.cinema.ui.player

/**
 * Practical live-edge policy for HLS/DASH playback.
 *
 * Keep a cushion behind the edge for segment jitter, allow only gentle speed
 * correction around the target, and jump forward only when the drift is large
 * or the viewer explicitly presses "Jump to live". A razor-thin target or
 * aggressive catch-up causes constant seek/rebuffer loops on TV boxes.
 */
internal const val LIVE_TARGET_OFFSET_MS = 4_500L
internal const val LIVE_MIN_OFFSET_MS = 2_500L
internal const val LIVE_MAX_OFFSET_MS = 12_000L
internal const val LIVE_MIN_PLAYBACK_SPEED = 0.98f
internal const val LIVE_MAX_PLAYBACK_SPEED = 1.02f
internal const val LIVE_JUMP_DRIFT_MS = 15_000L
internal const val LIVE_DRIFT_CHECK_MS = 5_000L
/** After a manual seek, leave the viewer's chosen spot alone for this long. */
internal const val LIVE_AUTO_JUMP_QUIET_MS = 30_000L

/** True when a forward jump to the live edge is justified. */
internal fun shouldJumpToLive(driftMs: Long, userRequested: Boolean = false): Boolean =
    userRequested || driftMs >= LIVE_JUMP_DRIFT_MS
