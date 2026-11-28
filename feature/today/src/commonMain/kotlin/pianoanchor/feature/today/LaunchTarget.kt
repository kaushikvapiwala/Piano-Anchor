package pianoanchor.feature.today

/** The screen the app opens first. */
public enum class LaunchTarget {
    /** "Who's practising?": two or more learners and the learner has not been asked yet. */
    PICKER,

    /** The onboarding: a fresh install (its first step asks the name), or a learner who never finished it. */
    ONBOARDING,

    /** Today. */
    TODAY,
}

/**
 * Where the app opens with [learners] on the phone: the picker when there are 2 or more and [askWho] (a cold start,
 * or a learner was deleted); else the onboarding while the active learner has not finished it ([onboarded] false, and
 * always with no learner); else Today. Pure so both start-up cases are unit tested.
 */
public fun launchTarget(
    learners: Int,
    onboarded: Boolean,
    askWho: Boolean,
): LaunchTarget =
    when {
        learners >= 2 && askWho -> LaunchTarget.PICKER
        learners == 0 || !onboarded -> LaunchTarget.ONBOARDING
        else -> LaunchTarget.TODAY
    }
