package pianoanchor.core.ports

import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.testing.FakeAttemptRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class AttemptRepositoryPortDefaultsTest {
    @Test
    fun theFirstCleanUnaidedWaitRunAsksForNoPedalPressesByDefault() =
        runTest {
            val repository: AttemptRepositoryPort = FakeAttemptRepository()
            val startedAt = Instant.fromEpochSeconds(1_000)
            repository.save(
                Attempt(
                    id = "a-1",
                    passageId = "c-d-e",
                    deviceId = "usb-1",
                    startedAt = startedAt,
                    durationNanos = 1,
                    stepCount = 1,
                    wrongNotes = 0,
                    incompleteChords = 0,
                    accuracy = 1.0,
                    band = Band.CLEAN,
                    events = emptyList(),
                    tempoBpm = null,
                    playedNotes = emptyList(),
                    hintShown = false,
                ),
            )
            assertEquals(startedAt, repository.firstCleanUnaidedWaitRun("c-d-e"))
        }
}
