package com.streamline.cinema.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RequestHeadersTest {

    @Test
    fun mediaRequestPropertiesCarryOneUserAgentAndCleanOrigin() {
        val props = requestProperties(
            userAgent = "StreamLine/1.0",
            headers = mapOf(
                "user-agent" to "Addon/2.0",
                "Origin" to "https://cdn.example:443/live/index.m3u8?token=1",
                "Referer" to "https://page.example/watch"
            )
        )
        assertEquals(1, props.keys.count { it.equals("User-Agent", ignoreCase = true) })
        assertEquals("Addon/2.0", props["User-Agent"])
        // Origin drops its path and default port; Referer keeps its path.
        assertEquals("https://cdn.example", props["Origin"])
        assertEquals("https://page.example/watch", props["Referer"])
        assertFalse(props.containsKey("Host"))
    }

    @Test
    fun mediaRequestPropertiesUseTheConfiguredAgentWhenTheAddonHasNone() {
        val props = requestProperties(
            userAgent = "TiviMate/5.0",
            headers = mapOf("X-Token" to "abc")
        )
        assertEquals("TiviMate/5.0", props["User-Agent"])
        assertEquals("abc", props["X-Token"])
    }
}
