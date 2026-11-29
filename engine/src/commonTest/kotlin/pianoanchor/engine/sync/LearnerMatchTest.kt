package pianoanchor.engine.sync

import pianoanchor.core.model.LearnerProfile
import kotlin.test.Test
import kotlin.test.assertEquals

class LearnerMatchTest {
    private fun learner(
        id: String,
        name: String,
    ) = LearnerProfile(id, name, at(10))

    @Test
    fun `same name matches case-insensitively`() {
        val local = learner("l1", "Ann")
        val remote = learner("r1", " ann".trim().uppercase())
        assertEquals(listOf(MatchProposal(local, remote)), LearnerMatch.propose(listOf(local), listOf(remote)))
    }

    @Test
    fun `two remote learners with that name propose none`() {
        val local = learner("l1", "Ann")
        val remote = listOf(learner("r1", "Ann"), learner("r2", "ANN"))
        assertEquals(listOf(MatchProposal(local, null)), LearnerMatch.propose(listOf(local), remote))
    }

    @Test
    fun `no remote learners proposes none`() {
        val locals = listOf(learner("l1", "Ann"), learner("l2", "Ben"))
        assertEquals(locals.map { MatchProposal(it, null) }, LearnerMatch.propose(locals, emptyList()))
    }

    @Test
    fun `a different name proposes none`() {
        val local = learner("l1", "Ann")
        assertEquals(
            listOf(MatchProposal(local, null)),
            LearnerMatch.propose(listOf(local), listOf(learner("r1", "Ben"))),
        )
    }

    @Test
    fun `two local learners never claim the same remote learner`() {
        val first = learner("l1", "Ann")
        val second = learner("l2", "ann")
        val remote = learner("r1", "Ann")
        assertEquals(
            listOf(MatchProposal(first, remote), MatchProposal(second, null)),
            LearnerMatch.propose(listOf(first, second), listOf(remote)),
        )
    }
}
