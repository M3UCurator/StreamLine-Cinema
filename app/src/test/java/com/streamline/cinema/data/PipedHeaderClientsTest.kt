package com.streamline.cinema.data

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue

class PipedHeaderClientsTest {

    private val servers = mutableListOf<HttpServer>()

    @After
    fun stopServers() {
        servers.forEach { it.stop(0) }
        servers.clear()
    }

    private fun start(vararg routes: Pair<String, (HttpExchange) -> Unit>): String {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        routes.forEach { (path, handler) ->
            server.createContext(path) { exchange -> handler(exchange) }
        }
        server.start()
        servers += server
        return "http://${InetAddress.getLoopbackAddress().hostAddress}:${server.address.port}"
    }

    private fun redirect(exchange: HttpExchange, location: String) {
        exchange.responseHeaders.add("Location", location)
        exchange.sendResponseHeaders(302, -1)
        exchange.close()
    }

    private fun text(exchange: HttpExchange, body: String) {
        val bytes = body.toByteArray()
        exchange.sendResponseHeaders(200, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun header(exchange: HttpExchange, name: String): String? =
        exchange.requestHeaders.entries
            .firstOrNull { it.key.equals(name, ignoreCase = true) }
            ?.value?.firstOrNull()

    @Test
    fun networkInterceptorAddsHeadersToInitialAndRedirectedRequests() {
        val seen = ConcurrentLinkedQueue<Map<String, String?>>()
        val base = start(
            "/start" to { exchange ->
                seen.add(mapOf("X-Test" to header(exchange, "X-Test"), "Referer" to header(exchange, "Referer")))
                redirect(exchange, "/final")
            },
            "/final" to { exchange ->
                seen.add(mapOf("X-Test" to header(exchange, "X-Test"), "Referer" to header(exchange, "Referer")))
                text(exchange, "ok")
            }
        )
        val client = PipedHeaderClients.clientFor(
            OkHttpClient(),
            mapOf("X-Test" to "value", "Referer" to "https://site/")
        )
        val response = client.newCall(Request.Builder().url("$base/start").build()).execute()
        assertEquals(200, response.code)
        assertEquals("ok", response.body?.string())
        assertTrue("expected at least two requests", seen.size >= 2)
        seen.forEach { headers ->
            assertEquals("value", headers["X-Test"])
            assertEquals("https://site/", headers["Referer"])
        }
    }

    @Test
    fun emptyHeadersReturnTheBaseClient() {
        val base = OkHttpClient()
        val derived = PipedHeaderClients.clientFor(base, emptyMap())
        assertTrue(derived === base)
    }
}