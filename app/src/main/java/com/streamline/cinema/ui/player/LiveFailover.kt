package com.streamline.cinema.ui.player

/** Delay before a live channel switches to its next source on its own. */
internal const val LIVE_FAILOVER_DELAY_MS = 400L

/** Note shown while sources are still being probed. */
internal const val SEARCHING_MORE_SOURCES_NOTE = "Searching more sources…"

/**
 * Whether the error panel shows a TRY NEXT SOURCE button.
 *
 * Live channels switch source on their own, so the button is only for movies
 * and shows. It also needs at least one other source to switch to.
 */
internal fun errorPanelHasNextSource(
    isLive: Boolean,
    nextFailoverAvailable: Boolean
): Boolean = !isLive && nextFailoverAvailable

/**
 * Note shown when no source could be switched to. Null for a single source,
 * where switching is not possible.
 */
internal fun allSourcesFailedNote(optionsSize: Int): String? =
    if (optionsSize > 1) "All $optionsSize sources failed" else null