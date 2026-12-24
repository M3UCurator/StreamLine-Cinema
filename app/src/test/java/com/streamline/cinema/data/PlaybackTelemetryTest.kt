package com.streamline.cinema.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class PlaybackTelemetryTest {

    @Before
    fun reset() = PlaybackTelemetry.reset()

    @After
    fun cleanUp() = PlaybackTelemetry.reset()

    @Test
    fun countersAccumulateAndReset() {
        PlaybackTelemetry.record(PlaybackTelemetry.Counter.RECOVERY_ATTEMPT)
        PlaybackTelemetry.record(PlaybackTelemetry.Counter.RECOVERY_ATTEMPT)
        PlaybackTelemetry.record(PlaybackTelemetry.Counter.PROXY_LEASE_RELEASED, 3)

        assertEquals(2L, PlaybackTelemetry.count(PlaybackTelemetry.Counter.RECOVERY_ATTEMPT))
        assertEquals(3L, PlaybackTelemetry.count(PlaybackTelemetry.Counter.PROXY_LEASE_RELEASED))
        assertEquals(0L, PlaybackTelemetry.count(PlaybackTelemetry.Counter.HEALTH_AUDIO_UNDERRUN))

        PlaybackTelemetry.reset()
        assertEquals(0L, PlaybackTelemetry.count(PlaybackTelemetry.Counter.RECOVERY_ATTEMPT))
    }
}
