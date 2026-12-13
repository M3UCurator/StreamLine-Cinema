package com.streamline.cinema.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class HandoffRetryTest {

    private fun decide(
        phase: HandoffPhase,
        sameLaunch: Boolean = true,
        activityStarted: Boolean = true,
        leftForeground: Boolean = false,
        windowFocus: Boolean = true,
        retrying: Boolean = false,
        hasTarget: Boolean = true,
        hasNextCandidate: Boolean = true
    ): HandoffDecision = decideHandoff(
        phase = phase,
        sameLaunch = sameLaunch,
        activityStarted = activityStarted,
        leftForeground = leftForeground,
        windowFocus = windowFocus,
        retrying = retrying,
        hasTarget = hasTarget,
        hasNextCandidate = hasNextCandidate
    )

    // --- a timer that no longer owns the hand-off does nothing -----------

    @Test
    fun anOlderLaunchTimerNeverActs() {
        assertEquals(HandoffDecision.None, decide(HandoffPhase.Timeout, sameLaunch = false))
        assertEquals(HandoffDecision.None, decide(HandoffPhase.Grace, sameLaunch = false))
    }

    @Test
    fun aTimerStopsWhenTheScreenIsNoLongerActive() {
        assertEquals(HandoffDecision.None, decide(HandoffPhase.Timeout, activityStarted = false))
        assertEquals(HandoffDecision.None, decide(HandoffPhase.Grace, activityStarted = false))
    }

    @Test
    fun leavingTheScreenWinsOverEveryOtherSignal() {
        assertEquals(
            HandoffDecision.None,
            decide(HandoffPhase.Grace, activityStarted = false, retrying = true, hasNextCandidate = false)
        )
    }

    // --- proof that the player started -----------------------------------

    @Test
    fun aPauseAfterTheLaunchCountsAsACleanStart() {
        assertEquals(HandoffDecision.Landed, decide(HandoffPhase.Timeout, leftForeground = true))
        assertEquals(HandoffDecision.Landed, decide(HandoffPhase.Grace, leftForeground = true))
    }

    @Test
    fun aLateWindowIsCountedAndNeverGetsASecondLaunch() {
        // No pause at the timeout, so the grace delay starts. The pause lands
        // during the delay: the second check sees it and settles.
        assertEquals(HandoffDecision.WaitForGrace, decide(HandoffPhase.Timeout))
        assertEquals(HandoffDecision.Landed, decide(HandoffPhase.Grace, leftForeground = true))
    }

    @Test
    fun aLostWindowFocusAlsoCountsAsAStart() {
        // A floating or split-window player can cover the screen without
        // pausing it. A window without the focus means something is in front.
        assertEquals(HandoffDecision.Landed, decide(HandoffPhase.Grace, windowFocus = false))
    }

    // --- the one-player-at-a-time rule -----------------------------------

    @Test
    fun theTimeoutOnlyArmsTheGraceAndLaunchesNothing() {
        assertEquals(HandoffDecision.WaitForGrace, decide(HandoffPhase.Timeout))
    }

    @Test
    fun theNextPlayerStartsOnlyAfterTheGraceShowsNothing() {
        assertEquals(HandoffDecision.Retry, decide(HandoffPhase.Grace))
    }

    @Test
    fun aRunningRetryIsNeverJoinedByAnother() {
        assertEquals(HandoffDecision.GiveUp, decide(HandoffPhase.Grace, retrying = true))
    }

    @Test
    fun theFocusIsKeptWhenNoElseShowsLifeAndAPlayerIsLeft() {
        // The rule holds whatever the other inputs say while the focus is lost.
        assertEquals(
            HandoffDecision.Landed,
            decide(HandoffPhase.Grace, windowFocus = false, retrying = true, hasNextCandidate = false)
        )
    }

    @Test
    fun theChainEndsInsteadOfLaunchingNothing() {
        assertEquals(HandoffDecision.GiveUp, decide(HandoffPhase.Grace, hasNextCandidate = false))
        assertEquals(HandoffDecision.GiveUp, decide(HandoffPhase.Grace, hasTarget = false))
        assertEquals(
            HandoffDecision.GiveUp,
            decide(HandoffPhase.Grace, hasTarget = false, hasNextCandidate = false)
        )
    }

    // --- a whole verification, step by step ------------------------------

    @Test
    fun oneHandoffLaunchIsMadePerChainStepAndNoMore() {
        // A three-player chain where no player ever starts. Walk it the way the
        // screen does and count the launches.
        val chain = listOf("vlc", "mpv", "just")
        var step = 0
        var generation = 1
        var launches = 0
        val launchesPerGeneration = mutableListOf<Int>()

        while (true) {
            var launchedThisStep = 0
            val myGeneration = generation

            val timeout = decide(
                HandoffPhase.Timeout,
                sameLaunch = generation == myGeneration,
                hasNextCandidate = step + 1 < chain.size
            )
            assertEquals(HandoffDecision.WaitForGrace, timeout)

            val grace = decide(
                HandoffPhase.Grace,
                sameLaunch = generation == myGeneration,
                retrying = false,
                hasNextCandidate = step + 1 < chain.size
            )
            if (grace == HandoffDecision.Retry) {
                launches++
                launchedThisStep++
                step++
                generation++ // handOffTo arms the proof, which bumps the number
                // The timer that asked for the launch is now stale.
                assertEquals(
                    HandoffDecision.None,
                    decide(HandoffPhase.Timeout, sameLaunch = generation == myGeneration)
                )
                launchesPerGeneration.add(launchedThisStep)
                continue
            }
            assertEquals(HandoffDecision.GiveUp, grace)
            break
        }

        assertEquals(2, launches) // three players, so two fallbacks
        assertEquals(listOf(1, 1), launchesPerGeneration)
        assertEquals(chain.lastIndex, step)
    }

    @Test
    fun aLaunchThatStartsNothingElseStopsTheChainAtOnce() {
        // First timer retries, but the next attempt pauses the screen. The
        // second timer must settle, not launch a third player.
        assertEquals(HandoffDecision.Retry, decide(HandoffPhase.Grace))
        assertEquals(HandoffDecision.Landed, decide(HandoffPhase.Grace, leftForeground = true))
    }
}
