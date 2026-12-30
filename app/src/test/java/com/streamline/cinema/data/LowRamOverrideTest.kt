package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LowRamOverrideTest {

    @Test
    fun lowRamOverrideRoundTripsNull() {
        val stored = AppSettings().copy(lowRamOverride = null).normalized()
        val restored = AppSettings.fromJson(stored.toJson())
        assertNull(restored.lowRamOverride)
    }

    @Test
    fun lowRamOverrideRoundTripsTrue() {
        val stored = AppSettings().copy(lowRamOverride = true).normalized()
        val restored = AppSettings.fromJson(stored.toJson())
        assertEquals(true, restored.lowRamOverride)
    }

    @Test
    fun lowRamOverrideRoundTripsFalse() {
        val stored = AppSettings().copy(lowRamOverride = false).normalized()
        val restored = AppSettings.fromJson(stored.toJson())
        assertEquals(false, restored.lowRamOverride)
    }
}