package com.streamline.cinema.ui.player

/**
 * Which check of a hand-off is asking. [Timeout] runs once the target had the
 * full timeout to cover the screen. [Grace] runs a short moment later, so a
 * slow window that appears just after the timeout is still counted.
 */
internal enum class HandoffPhase { Timeout, Grace }

/** What the screen should do with a hand-off that is being verified. */
internal enum class HandoffDecision {
    /** Do nothing: a newer launch owns the hand-off, or the screen is not active. */
    None,

    /** The target is in front. Clear the hand-off state and keep playing there. */
    Landed,

    /** Look again after the grace delay. Nothing is launched yet. */
    WaitForGrace,

    /** Start the next player in the chain. */
    Retry,

    /** No player is left. Report the failure and stay in the built-in player. */
    GiveUp
}

/**
 * Decides what a hand-off verification step does next. Pure, so the rule that
 * only one player may start at a time can be tested without a device.
 *
 * The rule: a launch is only made when its own [myGeneration] is still the
 * current one, the previous attempt showed no sign of life, nothing else is in
 * front, no other retry is running, and a next player exists.
 *
 * @param sameLaunch the label and the launch generation still match this timer.
 * @param activityStarted the player screen is still at least STARTED.
 * @param leftForeground the screen paused or stopped after the launch.
 * @param windowFocus this app's window holds the focus.
 * @param retrying another retry is already starting a player.
 * @param hasTarget there is still a target to launch.
 * @param hasNextCandidate the chain has a player after the current step.
 */
internal fun decideHandoff(
    phase: HandoffPhase,
    sameLaunch: Boolean,
    activityStarted: Boolean,
    leftForeground: Boolean,
    windowFocus: Boolean,
    retrying: Boolean,
    hasTarget: Boolean,
    hasNextCandidate: Boolean
): HandoffDecision {
    if (!sameLaunch || !activityStarted) return HandoffDecision.None
    if (leftForeground) return HandoffDecision.Landed
    if (phase == HandoffPhase.Timeout) return HandoffDecision.WaitForGrace
    // The app lost the focus after the timeout: another window is in front, so
    // the player did start and a second launch would sit on top of it.
    if (!windowFocus) return HandoffDecision.Landed
    if (retrying || !hasTarget || !hasNextCandidate) return HandoffDecision.GiveUp
    return HandoffDecision.Retry
}
