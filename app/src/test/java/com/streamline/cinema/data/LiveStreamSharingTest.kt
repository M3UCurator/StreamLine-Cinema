package com.streamline.cinema.data

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tuning a channel while the neighbour prefetch is still running must reuse
 * that one addon lookup. If the prefetch is cancelled while the tune is still
 * active, the tune falls back and resolves the channel itself.
 */
class LiveStreamSharingTest {

    private var server: HttpServer? = null
    private val executor = Executors.newFixedThreadPool(4)
    private val releaseFirst = CountDownLatch(1)

    @After
    fun stopServer() {
        releaseFirst.countDown()
        server?.stop(0)
        executor.shutdownNow()
    }

    @Test
    fun tuneDuringPrefetchUsesOneAddonLookup() = runBlocking {
        val lookups = AtomicInteger()
        val entered = CompletableDeferred<Unit>()
        val base = start { exchange ->
            lookups.incrementAndGet()
            entered.complete(Unit)
            releaseFirst.await(5, TimeUnit.SECONDS)
            respond(exchange)
        }
        val hub = LiveStreamHub(resolver(base))
        val channel = channel(base)

        val prefetch = launch(Dispatchers.Default) { hub.prefetch(channel) }
        entered.await()
        // UNDISPATCHED starts the tune and stops at the in-flight await.
        val tune = async(start = CoroutineStart.UNDISPATCHED) { hub.liveStream(channel) }
        releaseFirst.countDown()
        prefetch.join()
        val result = tune.await()

        assertEquals("https://cdn.example/live/ch1.m3u8", result.option?.url)
        assertEquals(1, lookups.get())
    }

    @Test
    fun tuneFallsBackWhenPrefetchIsCancelled() = runBlocking {
        val lookups = AtomicInteger()
        val entered = CompletableDeferred<Unit>()
        val base = start { exchange ->
            if (lookups.incrementAndGet() == 1) {
                entered.complete(Unit)
                releaseFirst.await(5, TimeUnit.SECONDS)
            }
            respond(exchange)
        }
        val hub = LiveStreamHub(resolver(base))
        val channel = channel(base)

        val prefetch = launch(Dispatchers.Default) { hub.prefetch(channel) }
        entered.await()
        val tune = async(start = CoroutineStart.UNDISPATCHED) { hub.liveStream(channel) }
        prefetch.cancelAndJoin()
        val result = tune.await()

        assertEquals("https://cdn.example/live/ch1.m3u8", result.option?.url)
        assertEquals(2, lookups.get())
    }

    private fun resolver(base: String): suspend (LiveChannel) -> LiveStreamResult = { channel ->
        val stream = StremioAddons.fetchStreams("$base/manifest.json", channel.type, channel.id)
            .firstOrNull { !it.url.isNullOrBlank() }
        if (stream == null) {
            LiveStreamResult(error = "no streams")
        } else {
            LiveStreamResult(option = PlaybackOption(name = channel.name, url = stream.url!!))
        }
    }

    private fun channel(base: String) = LiveChannel(
        id = "ch1",
        name = "Channel 1",
        type = "live",
        addonUrl = "$base/manifest.json"
    )

    private fun start(handler: (HttpExchange) -> Unit): String {
        val created = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        created.executor = executor
        created.createContext("/stream/live/ch1.json") { exchange -> handler(exchange) }
        created.start()
        server = created
        return "http://127.0.0.1:${created.address.port}"
    }

    private fun respond(exchange: HttpExchange) {
        val bytes =
            """{"streams":[{"name":"1080p","url":"https://cdn.example/live/ch1.m3u8"}]}""".toByteArray()
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(200, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
}
