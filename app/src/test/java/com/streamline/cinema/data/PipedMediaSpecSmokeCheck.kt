package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PipedMediaSpecSmokeCheck {
    @Test
    fun standardPipeUrl() {
        val spec = parsePipedMediaUrl(
            "https://cdn/live.m3u8|User-Agent=VLC%2F3.0&Referer=https%3A%2F%2Fsite%2F&Accept=text%2Fhtml"
        )
        assertEquals("https://cdn/live.m3u8", spec.uri)
        assertEquals("https://cdn/live.m3u8", spec.url)
        assertEquals("VLC/3.0", spec.headers["User-Agent"])
        assertEquals("https://site/", spec.headers["Referer"])
        assertEquals("text/html", spec.headers["Accept"])
    }

    @Test
    fun plusAsSpace() {
        val spec = parsePipedMediaUrl("https://cdn/a.mkv|X-Token=abc+def&Cookie=sid%3D1%26v%3D2")
        assertEquals("abc def", spec.headers["X-Token"])
        assertEquals("sid=1&v=2", spec.headers["Cookie"])
    }

    @Test
    fun trailingSlashPreserved() {
        val spec = parsePipedMediaUrl("https://cdn/a.m3u8|Referer=https://site/")
        assertEquals("https://site/", spec.headers["Referer"])
    }

    @Test
    fun malformedAndTruncated() {
        val spec = parsePipedMediaUrl("https://cdn/a.m3u8|junk&Host=evil&Bad Name=x&Referer=\"https://site/\"|")
        assertEquals("https://cdn/a.m3u8", spec.uri)
        assertEquals(1, spec.headers.size)
        assertEquals("https://site/", spec.headers["Referer"])
    }

    @Test
    fun nonPipedUnchanged() {
        val spec = parsePipedMediaUrl("https://cdn/a.m3u8")
        assertEquals("https://cdn/a.m3u8", spec.uri)
        assertTrue(spec.headers.isEmpty())
    }

    @Test
    fun caseInsensitiveDuplicates() {
        val spec = parsePipedMediaUrl("https://cdn/a.m3u8|user-agent=One&User-Agent=Two")
        assertEquals(1, spec.headers.size)
        assertEquals("Two", spec.headers["USER-AGENT"])
    }

    @Test
    fun invalidEscapeFallsBack() {
        val spec = parsePipedMediaUrl("https://cdn/a.m3u8|X=%ZZ")
        assertEquals("%ZZ", spec.headers["X"])
    }

    @Test
    fun firstPipeOnly() {
        val spec = parsePipedMediaUrl("https://cdn/a|b.m3u8|Referer=https://site/")
        assertEquals("https://cdn/a", spec.uri)
        assertEquals("https://site/", spec.headers["Referer"])
    }
}