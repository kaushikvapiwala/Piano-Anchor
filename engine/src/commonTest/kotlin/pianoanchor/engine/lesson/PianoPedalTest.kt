package pianoanchor.engine.lesson

import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.Instrument
import pianoanchor.testing.FakeInstrumentRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class PianoPedalTest {
    private val instruments = FakeInstrumentRepository()
    private val t1 = Instant.fromEpochSeconds(1_000)
    private val t2 = Instant.fromEpochSeconds(2_000)
    private val t3 = Instant.fromEpochSeconds(3_000)

    private fun piano(
        id: String,
        seen: Instant,
    ) = Instrument(id, "Piano $id", null, seen, seen)

    @Test
    fun aStoredPianoWithoutAPedalIsFalse() =
        runTest {
            instruments.upsert(piano("A", t1))
            instruments.setSustainPedal("A", false, t2)
            assertEquals(false, PianoPedal.has(instruments, "A"))
        }

    @Test
    fun anUnknownDeviceIsTrueEvenWhenTheLastPianoHasNone() =
        runTest {
            instruments.upsert(piano("A", t1))
            instruments.setSustainPedal("A", false, t2)
            assertEquals(true, PianoPedal.has(instruments, "B"))
        }

    @Test
    fun noDeviceUsesThePianoSeenLast() =
        runTest {
            instruments.upsert(piano("A", t1))
            instruments.setSustainPedal("A", false, t1)
            instruments.upsert(piano("B", t2))
            assertEquals(true, PianoPedal.has(instruments, null))
            instruments.upsert(piano("A", t3))
            assertEquals(false, PianoPedal.has(instruments, null))
        }

    @Test
    fun nothingStoredIsTrue() =
        runTest {
            assertEquals(true, PianoPedal.has(instruments, null))
            assertEquals(true, PianoPedal.has(instruments, "A"))
        }

    @Test
    fun aStorageFailureIsTrue() =
        runTest {
            instruments.upsert(piano("A", t1))
            instruments.setSustainPedal("A", false, t2)
            instruments.failing = true
            assertEquals(true, PianoPedal.has(instruments, "A"))
            assertEquals(true, PianoPedal.has(instruments, null))
        }
}
