package com.streamline.cinema.ui.player

import android.os.SystemClock

/**
 * Limits how often playback progress is written while several events (pause,
 * seek, quality change, background, close) can fire close together. A save is
 * allowed when enough time has passed since the last one, or when the caller
 * forces it for an important event.
 */
internal class ProgressSaveThrottle(
    private val minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private var lastSavedAtMs: Long = 0L
    private var hasSaved: Boolean = false

    fun shouldSave(force: Boolean = false): Boolean {
        val now = clock()
        if (!hasSaved || force || now - lastSavedAtMs >= minIntervalMs) {
            lastSavedAtMs = now
            hasSaved = true
            return true
        }
        return false
    }

    fun reset() {
        hasSaved = false
        lastSavedAtMs = 0L
    }

    companion object {
        const val DEFAULT_MIN_INTERVAL_MS = 2_000L
    }
}
