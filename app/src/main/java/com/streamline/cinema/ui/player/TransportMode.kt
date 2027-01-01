package com.streamline.cinema.ui.player

import com.streamline.cinema.data.StreamKind
import com.streamline.cinema.data.StreamUrls
import com.streamline.cinema.data.TransportVerdict

/** Which route the current tune may use. AUTO is the default and learns. */
internal enum class TransportMode(val label: String) {
    AUTO("AUTO"),
    DIRECT("DIRECT"),
    PROXY("PROXY")
}

/**
 * The path a tune should attempt.
 *
 * AUTO starts direct: it only yields to the loopback proxy when the engine
 * cannot reach https on its own (MPV), the origin has denied a direct request
 * before, or a direct attempt already failed during this tune. DIRECT and
 * PROXY pin the viewer's choice; an engine without direct TLS still falls back
 * to the proxy because the alternative is no playback at all.
 */
internal fun transportUsesDirect(
    mode: TransportMode,
    verdict: TransportVerdict?,
    canDirect: Boolean,
    autoDirectFailed: Boolean
): Boolean = when (mode) {
    TransportMode.DIRECT -> canDirect
    TransportMode.PROXY -> false
    TransportMode.AUTO -> canDirect && !autoDirectFailed && verdict != TransportVerdict.PROXY
}

/** How one attempt reaches its source through the loopback relay. */
internal enum class ProxyRoute {
    /** No relay needed: open the source URL directly. */
    NONE,
    /** Relay as an HLS playlist so relative segment URLs are rewritten. */
    HLS,
    /** Relay a single progressive stream byte for byte. */
    STREAM,
    /** Relay cannot follow the manifest's child URLs; fail clearly. */
    UNSUPPORTED_MANIFEST
}

/**
 * True when headers carry anything libVLC cannot send itself (only
 * User-Agent and Referer), so the stream must go through the loopback relay.
 */
internal fun vlcNeedsRelay(headers: Map<String, String>): Boolean =
    StreamUrls.sanitize(headers).keys.any { name ->
        !name.equals("User-Agent", ignoreCase = true) &&
            !name.equals("Referer", ignoreCase = true)
    }

/**
 * Picks the relay route for one attempt. An engine that cannot open HTTPS
 * itself (MPV), or a VLC stream whose headers need the relay, must use it:
 * HLS as a playlist, progressive as a stream (over http or https), and
 * DASH/SmoothStreaming rejected with a clear error instead of being handed
 * over directly.
 */
internal fun proxyRouteFor(
    direct: Boolean,
    canBypassProxy: Boolean,
    url: String,
    kind: StreamKind?,
    relayRequired: Boolean = false
): ProxyRoute {
    if (direct && !relayRequired) return ProxyRoute.NONE
    val resolvedKind = kind ?: StreamUrls.kindOf(url)
    if (resolvedKind == StreamKind.HLS) return ProxyRoute.HLS
    if (!relayRequired) {
        if (canBypassProxy) return ProxyRoute.NONE
        if (!url.startsWith("https://", ignoreCase = true)) return ProxyRoute.NONE
    }
    return when (resolvedKind) {
        StreamKind.DASH, StreamKind.SMOOTH -> ProxyRoute.UNSUPPORTED_MANIFEST
        else -> ProxyRoute.STREAM
    }
}

/** What to do when the proxy reports repeated upstream failures. */
internal enum class ProxyRecoveryAction {
    /** Ignore the trip: the stream is already handling an error or retry. */
    NONE,
    /** Leave the proxy for this tune and retry the origin directly. */
    SWITCH_DIRECT,
    /** No direct route exists: retry the same source through the proxy. */
    RETRY_SAME_SOURCE
}

/** Pure recovery policy for a proxy upstream trip, shared by all engines. */
internal fun proxyRecoveryAction(
    hasError: Boolean,
    directRoute: Boolean,
    transportMode: TransportMode,
    retryPending: Boolean,
    directFailed: Boolean,
    canBypassProxy: Boolean,
    requiresBrowserMask: Boolean = false
): ProxyRecoveryAction = when {
    hasError || directRoute || transportMode == TransportMode.PROXY -> ProxyRecoveryAction.NONE
    retryPending || directFailed || requiresBrowserMask -> ProxyRecoveryAction.NONE
    !canBypassProxy -> ProxyRecoveryAction.RETRY_SAME_SOURCE
    else -> ProxyRecoveryAction.SWITCH_DIRECT
}
