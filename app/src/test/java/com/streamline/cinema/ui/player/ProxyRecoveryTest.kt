package com.streamline.cinema.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class ProxyRecoveryTest {

    @Test
    fun proxyOnlyNativeEngineRetriesSameSourceThroughTheProxy() {
        val action = proxyRecoveryAction(
            hasError = false,
            directRoute = false,
            transportMode = TransportMode.AUTO,
            retryPending = false,
            directFailed = false,
            canBypassProxy = false
        )
        assertEquals(ProxyRecoveryAction.RETRY_SAME_SOURCE, action)
    }

    @Test
    fun engineWithDirectRouteSwitchesDirect() {
        val action = proxyRecoveryAction(
            hasError = false,
            directRoute = false,
            transportMode = TransportMode.AUTO,
            retryPending = false,
            directFailed = false,
            canBypassProxy = true
        )
        assertEquals(ProxyRecoveryAction.SWITCH_DIRECT, action)
    }

    @Test
    fun browserMaskedLiveOriginIsNotSwitchedToDirect() {
        val action = proxyRecoveryAction(
            hasError = false,
            directRoute = false,
            transportMode = TransportMode.AUTO,
            retryPending = false,
            directFailed = false,
            canBypassProxy = true,
            requiresBrowserMask = true
        )
        assertEquals(ProxyRecoveryAction.NONE, action)
    }

    @Test
    fun proxyTripIsIgnoredWhenRecoveryCannotSwitch() {
        val base = ProxyRecoveryActionInput(
            hasError = false,
            directRoute = false,
            transportMode = TransportMode.AUTO,
            retryPending = false,
            directFailed = false,
            canBypassProxy = true,
            requiresBrowserMask = false
        )
        val ignored = listOf(
            base.copy(hasError = true),
            base.copy(directRoute = true),
            base.copy(transportMode = TransportMode.PROXY),
            base.copy(retryPending = true),
            base.copy(directFailed = true),
            base.copy(requiresBrowserMask = true)
        )
        ignored.forEach { input ->
            assertEquals(
                ProxyRecoveryAction.NONE,
                proxyRecoveryAction(
                    hasError = input.hasError,
                    directRoute = input.directRoute,
                    transportMode = input.transportMode,
                    retryPending = input.retryPending,
                    directFailed = input.directFailed,
                    canBypassProxy = input.canBypassProxy,
                    requiresBrowserMask = input.requiresBrowserMask
                )
            )
        }
    }

    private data class ProxyRecoveryActionInput(
        val hasError: Boolean,
        val directRoute: Boolean,
        val transportMode: TransportMode,
        val retryPending: Boolean,
        val directFailed: Boolean,
        val canBypassProxy: Boolean,
        val requiresBrowserMask: Boolean
    )
}
