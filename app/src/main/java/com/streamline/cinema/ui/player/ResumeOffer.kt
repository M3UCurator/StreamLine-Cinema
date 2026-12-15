package com.streamline.cinema.ui.player

/** A paused position shorter than this is not worth a resume offer. */
internal const val RESUME_OFFER_MIN_MS = 15_000L

/** A position this close to the end means the title is effectively over. */
internal const val RESUME_OFFER_END_MARGIN_MS = 5_000L

/**
 * The position to offer when the viewer comes back from an external player, or
 * null when no offer should be shown.
 *
 * The app stays paused on the frame it handed off. It cannot know how far the
 * other player got, so the offer always names this saved spot. Live streams
 * have no spot to return to, a very early pause carries no useful position,
 * and a spot inside the closing seconds would only replay the end.
 *
 * Pure, so the rules are tested without a device.
 *
 * @param positionMs the saved playhead in milliseconds.
 * @param durationMs the title length in milliseconds, or 0 when unknown.
 * @param isLive true for a live channel or a live media item.
 */
internal fun resumeOfferPositionMs(
    positionMs: Long,
    durationMs: Long,
    isLive: Boolean
): Long? {
    if (isLive) return null
    if (positionMs < RESUME_OFFER_MIN_MS) return null
    if (durationMs > 0L && positionMs >= durationMs - RESUME_OFFER_END_MARGIN_MS) return null
    return positionMs
}
