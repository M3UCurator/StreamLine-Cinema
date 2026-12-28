package com.streamline.cinema.ui.player

import kotlin.math.ceil

internal data class UpNextState(
    val isVisible: Boolean = false,
    val remainingSeconds: Int = 0,
    val progress: Float = 0f
)

internal fun calculateUpNextState(
    currentPositionMs: Long,
    durationMs: Long,
    creditsStartMs: Long? = null,
    isMovie: Boolean = false,
    isDismissed: Boolean = false
): UpNextState {
    if (isDismissed || durationMs <= 0L) return UpNextState()

    val maxCountdownMs = if (isMovie) 60_000L else 30_000L
    val effectiveCreditsStartMs = when {
        // Use an explicit credits mark only when it sits in the last 5 minutes.
        creditsStartMs != null && creditsStartMs in (durationMs - 300_000L) until durationMs ->
            creditsStartMs
        // Short clips do not get the fallback countdown.
        durationMs > 180_000L -> durationMs - maxCountdownMs
        else -> return UpNextState()
    }
    if (currentPositionMs < effectiveCreditsStartMs) return UpNextState()

    val remainingMs = (durationMs - currentPositionMs).coerceIn(0L, maxCountdownMs)
    val totalWindowMs = (durationMs - effectiveCreditsStartMs).coerceIn(1L, maxCountdownMs)
    val progress = 1f - (remainingMs.toFloat() / totalWindowMs.toFloat())
    return UpNextState(
        isVisible = remainingMs > 0L,
        remainingSeconds = ceil(remainingMs / 1000.0).toInt(),
        progress = progress.coerceIn(0f, 1f)
    )
}

/** Guards for the episode hand-off so they can be unit tested without Compose. */
internal fun shouldArmPlayheadOffer(
    nextUpReady: Boolean,
    episodeSwitching: Boolean,
    hasNextSlot: Boolean
): Boolean = nextUpReady && !episodeSwitching && hasNextSlot

internal fun shouldProceedWallClockHandoff(
    exitRequested: Boolean,
    networkRecoveryBusy: Boolean
): Boolean = !exitRequested && !networkRecoveryBusy
