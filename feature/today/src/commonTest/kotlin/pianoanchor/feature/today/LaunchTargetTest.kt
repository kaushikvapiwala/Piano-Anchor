package pianoanchor.feature.today

import kotlin.test.Test
import kotlin.test.assertEquals

class LaunchTargetTest {
    @Test
    fun `cold start with two profiles opens the picker`() =
        assertEquals(LaunchTarget.PICKER, launchTarget(learners = 2, onboarded = true, askWho = true))

    @Test
    fun `cold start with many profiles opens the picker even if the last one never finished onboarding`() =
        assertEquals(LaunchTarget.PICKER, launchTarget(learners = 3, onboarded = false, askWho = true))

    @Test
    fun `one profile opens Today`() =
        assertEquals(LaunchTarget.TODAY, launchTarget(learners = 1, onboarded = true, askWho = true))

    @Test
    fun `after the learner chose, two profiles open Today`() =
        assertEquals(LaunchTarget.TODAY, launchTarget(learners = 2, onboarded = true, askWho = false))

    @Test
    fun `a learner who has not finished onboarding resumes it`() {
        assertEquals(LaunchTarget.ONBOARDING, launchTarget(learners = 1, onboarded = false, askWho = true))
        assertEquals(LaunchTarget.ONBOARDING, launchTarget(learners = 2, onboarded = false, askWho = false))
    }

    @Test
    fun `no profile at all starts the onboarding that asks the name`() =
        assertEquals(LaunchTarget.ONBOARDING, launchTarget(learners = 0, onboarded = true, askWho = true))
}
