package com.streamline.cinema.ui.player

import androidx.media3.common.C
import androidx.media3.common.ParserException
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamLoadPolicyTest {

    private fun retry(
        status: Int? = null,
        parser: ParserException? = null,
        count: Int = 1,
        retryAfterMs: Long? = null,
        jitter: Double = 1.0
    ) = streamRetryDelayMs(status, parser, count, retryAfterMs, jitter)

    @Test
    fun transportFailuresBackOffExponentiallyAndCap() {
        assertEquals(500L, retry(count = 1))
        assertEquals(1_000L, retry(count = 2))
        assertEquals(2_000L, retry(count = 3))
        assertEquals(4_000L, retry(count = 4))
        assertEquals(8_000L, retry(count = 5))
        assertEquals(8_000L, retry(count = 40))
    }

    @Test
    fun definitive4xxIsFinalAndThrottlingIsNeverRetriedInTheLoader() {
        assertEquals(C.TIME_UNSET, retry(status = 401))
        assertEquals(C.TIME_UNSET, retry(status = 403))
        assertEquals(C.TIME_UNSET, retry(status = 404))
        // 429 backs off instead of hammering the provider; Retry-After wins.
        assertEquals(1_000L, retry(status = 429, count = 1))
        assertEquals(2_000L, retry(status = 429, count = 2))
        assertEquals(4_000L, retry(status = 429, count = 3))
        assertEquals(30_000L, retry(status = 429, count = 20))
        assertEquals(12_000L, retry(status = 429, count = 1, retryAfterMs = 12_000L))
        assertEquals(30_000L, retry(status = 429, count = 1, retryAfterMs = 120_000L))
        assertEquals(1_000L, retry(status = 429, count = 1, retryAfterMs = 1L))
        assertEquals(500L, retry(status = 408, count = 1))
        assertEquals(1_000L, retry(status = 408, count = 2))
        assertEquals(500L, retry(status = 500, count = 1))
        assertEquals(1_000L, retry(status = 503, count = 2))
    }

    @Test
    fun throttlingBackoffIsJitteredWithinSafeBounds() {
        val low = retry(status = 429, count = 1, retryAfterMs = 10_000L, jitter = 0.8)
        val high = retry(status = 429, count = 1, retryAfterMs = 10_000L, jitter = 1.2)
        assertEquals(8_000L, low)
        assertEquals(12_000L, high)
        // Jitter cannot collapse the wait to a tight retry loop.
        assertEquals(500L, retry(status = 429, count = 1, jitter = 0.1))
    }

    @Test
    fun unsupportedSyntaxFailsImmediately() {
        assertEquals(
            C.TIME_UNSET,
            retry(parser = ParserException.createForManifestWithUnsupportedFeature("x", null))
        )
        assertEquals(
            C.TIME_UNSET,
            retry(parser = ParserException.createForUnsupportedContainerFeature("x"))
        )
    }

    @Test
    fun malformedDataGetsOneRetryThenFails() {
        val manifest = ParserException.createForMalformedManifest("bad", null)
        assertEquals(500L, retry(parser = manifest, count = 1))
        assertEquals(C.TIME_UNSET, retry(parser = manifest, count = 2))

        val container = ParserException.createForMalformedContainer("bad", null)
        assertEquals(500L, retry(parser = container, count = 1))
        assertEquals(C.TIME_UNSET, retry(parser = container, count = 2))
    }
}
