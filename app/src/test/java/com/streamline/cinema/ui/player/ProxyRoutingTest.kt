package com.streamline.cinema.ui.player

import com.streamline.cinema.data.StreamKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyRoutingTest {

    @Test
    fun proxyOnlyEngineRelaysHttpsProgressiveAndHls() {
        assertEquals(
            ProxyRoute.STREAM,
            proxyRouteFor(
                direct = false,
                canBypassProxy = false,
                url = "https://cdn.example/movie.mp4",
                kind = null
            )
        )
        assertEquals(
            ProxyRoute.HLS,
            proxyRouteFor(
                direct = false,
                canBypassProxy = false,
                url = "https://cdn.example/live/index.m3u8",
                kind = StreamKind.HLS
            )
        )
    }

    @Test
    fun proxyOnlyEngineRejectsHttpsDashAndSmoothManifests() {
        assertEquals(
            ProxyRoute.UNSUPPORTED_MANIFEST,
            proxyRouteFor(
                direct = false,
                canBypassProxy = false,
                url = "https://cdn.example/movie/manifest.mpd",
                kind = StreamKind.DASH
            )
        )
        assertEquals(
            ProxyRoute.UNSUPPORTED_MANIFEST,
            proxyRouteFor(
                direct = false,
                canBypassProxy = false,
                url = "https://cdn.example/movie/Manifest",
                kind = StreamKind.SMOOTH
            )
        )
    }

    @Test
    fun liveHlsRouteStaysOnTheRelayWhenDirectIsUnavailable() {
        val url = "https://cdn.example/live/index.m3u8"
        // A direct path opens the channel without the loopback relay.
        assertEquals(
            ProxyRoute.NONE,
            proxyRouteFor(direct = true, canBypassProxy = true, url = url, kind = StreamKind.HLS)
        )
        // When the relay is required, a direct-capable engine still uses the
        // HLS route so relative segment URLs are rewritten.
        assertEquals(
            ProxyRoute.HLS,
            proxyRouteFor(direct = false, canBypassProxy = true, url = url, kind = StreamKind.HLS)
        )
        // A proxy-only engine must always relay live HLS.
        assertEquals(
            ProxyRoute.HLS,
            proxyRouteFor(direct = false, canBypassProxy = false, url = url, kind = StreamKind.HLS)
        )
    }

    @Test
    fun vlcNeedsRelayOnlyForHeadersItCannotSend() {
        assertFalse(vlcNeedsRelay(emptyMap()))
        assertFalse(vlcNeedsRelay(mapOf("User-Agent" to "A", "Referer" to "https://r/")))
        assertFalse(vlcNeedsRelay(mapOf("user-agent" to "A", "referer" to "https://r/")))
        assertTrue(vlcNeedsRelay(mapOf("User-Agent" to "A", "Cookie" to "s=1")))
        assertTrue(vlcNeedsRelay(mapOf("Origin" to "https://site")))
    }

    @Test
    fun relayRequiredHeadersRouteVlcStreamsThroughTheRelay() {
        // Progressive streams over http and https both use the relay when VLC
        // cannot send the headers itself.
        assertEquals(
            ProxyRoute.STREAM,
            proxyRouteFor(
                direct = true,
                canBypassProxy = true,
                url = "http://cdn.example/movie.mp4",
                kind = null,
                relayRequired = true
            )
        )
        assertEquals(
            ProxyRoute.STREAM,
            proxyRouteFor(
                direct = true,
                canBypassProxy = true,
                url = "https://cdn.example/movie.mp4",
                kind = null,
                relayRequired = true
            )
        )
        assertEquals(
            ProxyRoute.HLS,
            proxyRouteFor(
                direct = false,
                canBypassProxy = true,
                url = "https://cdn.example/live/index.m3u8",
                kind = StreamKind.HLS,
                relayRequired = true
            )
        )
        assertEquals(
            ProxyRoute.UNSUPPORTED_MANIFEST,
            proxyRouteFor(
                direct = false,
                canBypassProxy = true,
                url = "https://cdn.example/movie/manifest.mpd",
                kind = StreamKind.DASH,
                relayRequired = true
            )
        )
    }

    @Test
    fun directCapableEngineAndInsecureMpvStreamsStayDirect() {
        assertEquals(
            ProxyRoute.NONE,
            proxyRouteFor(
                direct = false,
                canBypassProxy = true,
                url = "https://cdn.example/movie.mp4",
                kind = null
            )
        )
        assertEquals(
            ProxyRoute.NONE,
            proxyRouteFor(
                direct = false,
                canBypassProxy = false,
                url = "http://cdn.example/movie.mp4",
                kind = null
            )
        )
        assertEquals(
            ProxyRoute.NONE,
            proxyRouteFor(
                direct = true,
                canBypassProxy = false,
                url = "https://cdn.example/movie.mp4",
                kind = null
            )
        )
    }
}
