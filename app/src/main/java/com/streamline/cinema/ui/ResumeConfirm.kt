package com.streamline.cinema.ui

import com.streamline.cinema.data.WatchProgress

/** A saved spot at or below this is not worth a confirmation prompt. */
internal const val RESUME_CONFIRM_MIN_POSITION_MS = 5_000L

/** A save older than this may no longer match where the viewer stopped. */
internal const val RESUME_STALE_AFTER_MS = 30L * 24 * 60 * 60 * 1_000L

/** A save this close to the end is likely in the credits or final scene. */
internal const val RESUME_NEAR_END_MARGIN_MS = 5L * 60_000L

/** A save this far into the title is treated as near the end. */
internal const val RESUME_NEAR_END_FRACTION = 0.95f

/**
 * True when a saved playhead needs the viewer to confirm before playback
 * starts. Normal, recent saves resume directly. Stale saves and saves near the
 * end ask first, because the old spot may be out of date or already finished.
 */
internal fun shouldConfirmResume(
    progress: WatchProgress?,
    nowMs: Long
): Boolean {
    if (progress == null || progress.positionMs <= RESUME_CONFIRM_MIN_POSITION_MS) return false
    return isStaleResume(progress, nowMs) || isNearEndResume(progress)
}

internal fun isStaleResume(progress: WatchProgress, nowMs: Long): Boolean {
    val updatedAt = progress.updatedAt
    if (updatedAt <= 0L) return true
    return nowMs - updatedAt >= RESUME_STALE_AFTER_MS
}

internal fun isNearEndResume(progress: WatchProgress): Boolean {
    if (progress.durationMs <= 0L) return false
    val remainingMs = progress.durationMs - progress.positionMs
    return remainingMs <= RESUME_NEAR_END_MARGIN_MS ||
        progress.fraction >= RESUME_NEAR_END_FRACTION
}
