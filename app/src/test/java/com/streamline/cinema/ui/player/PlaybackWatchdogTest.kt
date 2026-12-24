package com.streamline.cinema.ui.player

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakePlayer(
    override var playbackState: Int = Player.STATE_BUFFERING,
    override var hasError: Boolean = false,
    override var playWhenReady: Boolean = true,
    override var suppressionReason: Int = Player.PLAYBACK_SUPPRESSION_REASON_NONE,
    override var currentPosition: Long = 0L,
    override var bufferedPosition: Long = 0L
) : WatchdogPlayer

class PlaybackWatchdogTest {

    // --- tune deadline ---------------------------------------------------

    @Test
    fun tuneKeepsWaitingBeforeTheDeadline() {
        val watchdog = TuneWatchdog(startedAtMs = 1_000L, deadlineMs = 20_000L)
        val decision = watchdog.tick(
            FakePlayer(playbackState = Player.STATE_BUFFERING),
            nowMs = 20_999L,
            nativeError = false,
            canTryProxy = true,
            isHls = true
        )
        assertEquals(TuneDecision.Continue, decision)
    }

    @Test
    fun tuneStopsAtTheDeadlineEvenAtTheBoundary() {
        val watchdog = TuneWatchdog(startedAtMs = 1_000L, deadlineMs = 20_000L)
        val decision = watchdog.tick(
            FakePlayer(playbackState = Player.STATE_BUFFERING),
            nowMs = 21_000L,
            nativeError = false,
            canTryProxy = true,
            isHls = true
        )
        assertEquals(TuneDecision.TryProxy, decision)
    }

    @Test
    fun tuneReadyWinsOverAnExpiredDeadline() {
        val watchdog = TuneWatchdog(startedAtMs = 0L, deadlineMs = 20_000L)
        assertEquals(
            TuneDecision.Ready,
            watchdog.tick(FakePlayer(playbackState = Player.STATE_READY), 90_000L, false, false, true)
        )
    }

    @Test
    fun tuneAbortsWhenAnErrorAlreadyOwnsTheScreen() {
        val watchdog = TuneWatchdog(startedAtMs = 0L)
        assertEquals(
            TuneDecision.Aborted,
            watchdog.tick(FakePlayer(hasError = true), 1_000L, false, false, true)
        )
        assertEquals(
            TuneDecision.Aborted,
            watchdog.tick(FakePlayer(), 1_000L, nativeError = true, canTryProxy = true, isHls = true)
        )
    }

    @Test
    fun tuneFailsWhenTheProxyWasAlreadyTried() {
        val watchdog = TuneWatchdog(startedAtMs = 0L, deadlineMs = 20_000L)
        assertEquals(
            TuneDecision.Failed,
            watchdog.tick(FakePlayer(), 25_000L, false, canTryProxy = false, isHls = true)
        )
    }

    @Test
    fun vodDeadlineIsMoreGenerousThanLiveButStillBounded() {
        val watchdog = TuneWatchdog(startedAtMs = 0L, deadlineMs = VOD_TUNE_WATCHDOG_MS)
        assertEquals(
            TuneDecision.Continue,
            watchdog.tick(FakePlayer(), VOD_TUNE_WATCHDOG_MS - 1L, false, true, isHls = true)
        )
        assertEquals(
            TuneDecision.TryProxy,
            watchdog.tick(FakePlayer(), VOD_TUNE_WATCHDOG_MS, false, true, isHls = true)
        )
        assertEquals(
            TuneDecision.Failed,
            watchdog.tick(FakePlayer(), VOD_TUNE_WATCHDOG_MS, false, false, isHls = true)
        )
        assertTrue(VOD_TUNE_WATCHDOG_MS > LIVE_TUNE_WATCHDOG_MS)
    }

    @Test
    fun nativeLiveTuneRetriesNearThirtySecondsNotSixty() {
        assertEquals(30_000L, NATIVE_LIVE_TUNE_WATCHDOG_MS)
        assertEquals(NATIVE_LIVE_TUNE_WATCHDOG_MS, tuneWatchdogMs(isLive = true, nativeEngine = true))
        assertEquals(NATIVE_TUNE_WATCHDOG_MS, tuneWatchdogMs(isLive = false, nativeEngine = true))
        assertEquals(LIVE_TUNE_WATCHDOG_MS, tuneWatchdogMs(isLive = true, nativeEngine = false))
        assertEquals(VOD_TUNE_WATCHDOG_MS, tuneWatchdogMs(isLive = false, nativeEngine = false))
        assertTrue(NATIVE_LIVE_TUNE_WATCHDOG_MS < NATIVE_TUNE_WATCHDOG_MS)

        val watchdog = TuneWatchdog(
            startedAtMs = 0L,
            deadlineMs = tuneWatchdogMs(isLive = true, nativeEngine = true)
        )
        assertEquals(TuneDecision.Continue, watchdog.tick(FakePlayer(), 29_999L, false, true, true))
        assertEquals(TuneDecision.TryProxy, watchdog.tick(FakePlayer(), 30_000L, false, true, true))
    }

    @Test
    fun nativeLiveStallRetryStartsNearThirtySeconds() {
        // The live buffering grace ends at 30 s; the first live retry waits 1 s
        // more, so a stalled native live stream is retried near 30 s.
        assertEquals(31_000L, LIVE_BUFFERING_PROGRESS_GRACE_MS + stallRetryDelayMs(1, isLive = true))
        assertTrue(LIVE_BUFFERING_PROGRESS_GRACE_MS + stallRetryDelayMs(1, isLive = true) <= 31_000L)
    }

    @Test
    fun tuneOnlyFallsBackToTheProxyForHls() {
        val watchdog = TuneWatchdog(startedAtMs = 0L, deadlineMs = 20_000L)
        assertEquals(
            TuneDecision.Failed,
            watchdog.tick(FakePlayer(), 25_000L, false, canTryProxy = true, isHls = false)
        )
    }

    // --- mid-stream stall ------------------------------------------------

    @Test
    fun stallIsNotArmedUntilTheStreamReachedReady() {
        val watchdog = StallWatchdog(stallMs = 15_000L)
        val player = FakePlayer(playbackState = Player.STATE_BUFFERING)
        assertEquals(StallDecision.Idle, watchdog.tick(player, 0L, scrubbing = false))
        assertEquals(StallDecision.Idle, watchdog.tick(player, 60_000L, scrubbing = false))
    }

    @Test
    fun movingPlayheadNeverStalls() {
        val watchdog = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val player = FakePlayer(playbackState = Player.STATE_READY, currentPosition = 0L)
        var now = 0L
        repeat(60) {
            now += 1_000L
            player.currentPosition += 1_000L
            assertEquals(StallDecision.Progress, watchdog.tick(player, now, scrubbing = false))
        }
    }

    @Test
    fun frozenPlayheadStallsAfterTheWindow() {
        val watchdog = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val player = FakePlayer(playbackState = Player.STATE_READY, currentPosition = 5_000L)
        // First tick samples the playhead and starts the window.
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        assertEquals(StallDecision.Idle, watchdog.tick(player, 14_999L, scrubbing = false))
        assertEquals(StallDecision.Stalled, watchdog.tick(player, 15_000L, scrubbing = false))
    }

    @Test
    fun readyFrozenPlayheadStallsEvenWhileTheBufferGrows() {
        val watchdog = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val player = FakePlayer(
            playbackState = Player.STATE_READY,
            currentPosition = 10_000L,
            bufferedPosition = 30_000L
        )
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        var now = 0L
        repeat(15) {
            now += 1_000L
            player.bufferedPosition += 1_000L
            if (now < 15_000L) {
                assertEquals(StallDecision.Idle, watchdog.tick(player, now, scrubbing = false))
            }
        }
        assertEquals(StallDecision.Stalled, watchdog.tick(player, now, scrubbing = false))
    }

    @Test
    fun subThresholdJitterIsNotProgress() {
        val watchdog = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val player = FakePlayer(playbackState = Player.STATE_READY, currentPosition = 10_000L)
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        var now = 0L
        repeat(10) {
            now += 1_000L
            player.currentPosition = 10_000L + if (it % 2 == 0) 100L else 0L
            watchdog.tick(player, now, scrubbing = false)
        }
        player.currentPosition = 10_000L
        assertEquals(StallDecision.Stalled, watchdog.tick(player, 15_000L, scrubbing = false))
    }

    @Test
    fun slowPlayheadTrickleIsNotAStall() {
        // A starved CDN can advance the playhead by a few dozen milliseconds per
        // poll. No single tick reaches the threshold, but the accumulated
        // movement proves the stream is alive.
        val watchdog = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val player = FakePlayer(playbackState = Player.STATE_READY, currentPosition = 10_000L)
        var now = 0L
        var position = 10_000L
        assertEquals(StallDecision.Progress, watchdog.tick(player, now, scrubbing = false))
        repeat(300) {
            now += 1_000L
            position += 80L
            player.currentPosition = position
            assertNotEquals(StallDecision.Stalled, watchdog.tick(player, now, scrubbing = false))
        }
    }

    @Test
    fun bufferedTrickleDuringARefillIsNotAStall() {
        // The playhead is parked while the player refills after a seek; a slow
        // drip into the buffer must still keep the watchdog content.
        val watchdog = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val player = FakePlayer(
            playbackState = Player.STATE_READY,
            currentPosition = 60_000L,
            bufferedPosition = 75_000L
        )
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        player.currentPosition = 120_000L
        player.playbackState = Player.STATE_BUFFERING
        player.bufferedPosition = 120_050L
        assertEquals(StallDecision.Progress, watchdog.tick(player, 1_000L, scrubbing = false))
        var now = 1_000L
        repeat(60) {
            now += 1_000L
            player.bufferedPosition += 80L
            assertNotEquals(StallDecision.Stalled, watchdog.tick(player, now, scrubbing = false))
        }
    }

    @Test
    fun bufferingGetsTheTransportGraceNotTheStallWindow() {
        // VLC/mpv report the playhead as the buffered position, so a refill
        // freezes both values; Media3 can freeze both too while a segment read
        // is still inside its 20-45 s bound. Either way the stall window must
        // not cut a fill the transport is still working on.
        val watchdog = StallWatchdog(stallMs = 15_000L, bufferingGraceMs = 60_000L)
        val player = FakePlayer(
            playbackState = Player.STATE_READY,
            currentPosition = 30_000L
        )
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        player.playbackState = Player.STATE_BUFFERING
        assertEquals(StallDecision.Idle, watchdog.tick(player, 5_000L, scrubbing = false))
        assertEquals(StallDecision.Idle, watchdog.tick(player, 64_999L, scrubbing = false))
        assertEquals(StallDecision.Stalled, watchdog.tick(player, 65_000L, scrubbing = false))
    }

    @Test
    fun liveBufferingGetsThirtySecondsBeforeAStall() {
        // A stuck live channel must retry in about 30 s, not wait a full minute.
        val watchdog = StallWatchdog(
            stallMs = 15_000L,
            bufferingGraceMs = bufferingProgressGraceMs(isLive = true)
        )
        val player = FakePlayer(
            playbackState = Player.STATE_READY,
            currentPosition = 30_000L
        )
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        player.playbackState = Player.STATE_BUFFERING
        assertEquals(StallDecision.Idle, watchdog.tick(player, 5_000L, scrubbing = false))
        assertEquals(StallDecision.Idle, watchdog.tick(player, 34_999L, scrubbing = false))
        assertEquals(StallDecision.Stalled, watchdog.tick(player, 35_000L, scrubbing = false))
    }

    @Test
    fun vodBufferingKeepsSixtySecondsBeforeAStall() {
        // A film keeps the longer grace, because a refill near the end of a
        // progressive read still deserves the full transport bound.
        val watchdog = StallWatchdog(
            stallMs = 15_000L,
            bufferingGraceMs = bufferingProgressGraceMs(isLive = false)
        )
        val player = FakePlayer(
            playbackState = Player.STATE_READY,
            currentPosition = 30_000L
        )
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        player.playbackState = Player.STATE_BUFFERING
        assertEquals(StallDecision.Idle, watchdog.tick(player, 5_000L, scrubbing = false))
        assertEquals(StallDecision.Idle, watchdog.tick(player, 64_999L, scrubbing = false))
        assertEquals(StallDecision.Stalled, watchdog.tick(player, 65_000L, scrubbing = false))
    }

    @Test
    fun aBufferingPlayerIsNotDeclaredStalledInsideTheTransportBound() {
        val watchdog = StallWatchdog(stallMs = 15_000L)
        val player = FakePlayer(playbackState = Player.STATE_READY)
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        player.playbackState = Player.STATE_BUFFERING
        // A segment read is allowed 20 s through the proxy and 30-45 s on the
        // Media3 path; the 15 s freeze window must not pre-empt either.
        assertEquals(StallDecision.Idle, watchdog.tick(player, 15_000L, scrubbing = false))
        assertEquals(StallDecision.Idle, watchdog.tick(player, 74_999L, scrubbing = false))
        assertEquals(StallDecision.Stalled, watchdog.tick(player, 75_000L, scrubbing = false))
    }

    @Test
    fun backwardSeekRebaselinesTheWindow() {
        val watchdog = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val player = FakePlayer(playbackState = Player.STATE_READY, currentPosition = 120_000L)
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        assertEquals(StallDecision.Idle, watchdog.tick(player, 10_000L, scrubbing = false))
        // The user rewinds 90 s: the anchors drop, and the next frozen window
        // is measured from the new spot instead of the old high-water mark.
        player.currentPosition = 30_000L
        assertEquals(StallDecision.Progress, watchdog.tick(player, 11_000L, scrubbing = false))
        assertEquals(StallDecision.Idle, watchdog.tick(player, 25_999L, scrubbing = false))
        assertEquals(StallDecision.Stalled, watchdog.tick(player, 26_000L, scrubbing = false))
    }

    @Test
    fun backwardSeekInsideAFullBufferStaysAlive() {
        val watchdog = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val player = FakePlayer(
            playbackState = Player.STATE_READY,
            currentPosition = 300_000L,
            bufferedPosition = 600_000L
        )
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        // Rewind 60 s: the buffer already covers the new spot, so only the
        // playhead moves. Healthy playback must not be reported as frozen.
        player.currentPosition = 240_000L
        assertEquals(StallDecision.Progress, watchdog.tick(player, 1_000L, scrubbing = false))
        var now = 1_000L
        repeat(30) {
            now += 1_000L
            player.currentPosition += 1_000L
            assertEquals(StallDecision.Progress, watchdog.tick(player, now, scrubbing = false))
        }
    }

    @Test
    fun pauseResetsTheStallWindow() {
        val watchdog = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val player = FakePlayer(playbackState = Player.STATE_READY, currentPosition = 1_000L)
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        assertEquals(StallDecision.Idle, watchdog.tick(player, 10_000L, scrubbing = false))

        player.playWhenReady = false
        assertEquals(StallDecision.Idle, watchdog.tick(player, 12_000L, scrubbing = false))
        player.playWhenReady = true
        // The window restarts at the resume, so 14 s later it is still alive.
        assertEquals(StallDecision.Progress, watchdog.tick(player, 26_000L, scrubbing = false))
        assertEquals(StallDecision.Idle, watchdog.tick(player, 40_000L, scrubbing = false))
        assertEquals(StallDecision.Stalled, watchdog.tick(player, 41_000L, scrubbing = false))
    }

    @Test
    fun scrubbingAndAudioSuppressionResetTheWindow() {
        val watchdog = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val player = FakePlayer(playbackState = Player.STATE_READY, currentPosition = 1_000L)
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))

        assertEquals(StallDecision.Idle, watchdog.tick(player, 10_000L, scrubbing = true))
        player.suppressionReason = Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS
        assertEquals(StallDecision.Idle, watchdog.tick(player, 20_000L, scrubbing = false))
        player.suppressionReason = Player.PLAYBACK_SUPPRESSION_REASON_NONE
        assertEquals(StallDecision.Progress, watchdog.tick(player, 34_000L, scrubbing = false))
        assertEquals(StallDecision.Stalled, watchdog.tick(player, 49_000L, scrubbing = false))
    }

    @Test
    fun endedAndIdleStopTracking() {
        val watchdog = StallWatchdog(stallMs = 15_000L)
        val player = FakePlayer(playbackState = Player.STATE_READY)
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        player.playbackState = Player.STATE_ENDED
        assertEquals(StallDecision.Ended, watchdog.tick(player, 15_000L, scrubbing = false))

        val second = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val idle = FakePlayer(playbackState = Player.STATE_READY, currentPosition = 2_000L)
        assertEquals(StallDecision.Progress, second.tick(idle, 0L, scrubbing = false))
        idle.playbackState = Player.STATE_IDLE
        assertEquals(StallDecision.Idle, second.tick(idle, 5_000L, scrubbing = false))
    }

    @Test
    fun seekRebufferingWithAGrowingBufferIsNotAStall() {
        val watchdog = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val player = FakePlayer(
            playbackState = Player.STATE_READY,
            currentPosition = 60_000L,
            bufferedPosition = 75_000L
        )
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        // The user seeks: the playhead parks on the new spot while it downloads.
        player.currentPosition = 120_000L
        player.playbackState = Player.STATE_BUFFERING
        player.bufferedPosition = 121_000L
        assertEquals(StallDecision.Progress, watchdog.tick(player, 1_000L, scrubbing = false))
        var now = 1_000L
        repeat(30) {
            now += 1_000L
            player.bufferedPosition += 1_000L
            assertEquals(StallDecision.Progress, watchdog.tick(player, now, scrubbing = false))
        }
    }

    @Test
    fun bufferGrowthThatStopsStillStallsAfterTheTransportGrace() {
        val watchdog = StallWatchdog(stallMs = 15_000L, minProgressMs = 250L)
        val player = FakePlayer(
            playbackState = Player.STATE_READY,
            currentPosition = 10_000L,
            bufferedPosition = 30_000L
        )
        assertEquals(StallDecision.Progress, watchdog.tick(player, 0L, scrubbing = false))
        player.playbackState = Player.STATE_BUFFERING
        player.bufferedPosition = 31_000L
        assertEquals(StallDecision.Progress, watchdog.tick(player, 1_000L, scrubbing = false))
        // The fill stalls, but a slow read still has the transport's own
        // deadline to finish; only the grace running out ends it.
        assertEquals(StallDecision.Idle, watchdog.tick(player, 2_000L, scrubbing = false))
        assertEquals(StallDecision.Idle, watchdog.tick(player, 61_999L, scrubbing = false))
        assertEquals(StallDecision.Stalled, watchdog.tick(player, 62_000L, scrubbing = false))
    }

    // --- recovery budget -------------------------------------------------

    @Test
    fun recoveryBudgetsFavourLiveAndStayBounded() {
        assertTrue(stallRetryLimit(isLive = true) > stallRetryLimit(isLive = false))
        assertTrue(errorRetryLimit(isLive = true) > errorRetryLimit(isLive = false))

        // A film's first retry is quicker than a live one but its cap is lower.
        assertTrue(transientReconnectDelayMs(1, isLive = false) <
            transientReconnectDelayMs(1, isLive = true))
        assertEquals(15_000L, transientReconnectDelayMs(9, isLive = true))
        assertEquals(10_000L, transientReconnectDelayMs(9, isLive = false))
        assertEquals(2_000L, stallRetryDelayMs(1))
        assertEquals(8_000L, stallRetryDelayMs(100))
        // A live in-place retry skips the stop and the start gate, so it waits
        // less than a film's reload but still backs off as attempts grow.
        assertEquals(1_000L, stallRetryDelayMs(1, isLive = true))
        assertEquals(3_000L, stallRetryDelayMs(3, isLive = true))
        assertEquals(5_000L, stallRetryDelayMs(100, isLive = true))
        assertTrue(stallRetryDelayMs(1, isLive = true) < stallRetryDelayMs(1, isLive = false))
        assertEquals(8_000L, stallRetryDelayMs(100, isLive = false))
    }

    @Test
    fun providerLimitBackoffOutlastsTheNegativeCache() {
        // A film spends two waits before the source list, live spends four.
        assertEquals(4, providerRetryLimit(isLive = true))
        assertEquals(2, providerRetryLimit(isLive = false))

        // Every step clears Flussonic's two-minute ban window.
        assertEquals(20_000L, providerRetryDelayMs(1))
        assertEquals(45_000L, providerRetryDelayMs(2))
        assertEquals(90_000L, providerRetryDelayMs(3))
        assertEquals(120_000L, providerRetryDelayMs(4))
        assertEquals(120_000L, providerRetryDelayMs(9))
    }
}
