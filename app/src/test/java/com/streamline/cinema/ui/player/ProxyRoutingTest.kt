package com.streamline.cinema.ui.player

import com.streamline.cinema.data.StreamKind
import org.junit.Assert.assertEquals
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
