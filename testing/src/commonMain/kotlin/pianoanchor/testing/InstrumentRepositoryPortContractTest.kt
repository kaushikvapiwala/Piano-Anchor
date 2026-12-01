package pianoanchor.testing

import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.InstrumentIdentity
import pianoanchor.core.ports.InstrumentRepositoryPort
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

/** Behaviour every [InstrumentRepositoryPort] adapter must satisfy. Subclass it once per adapter. */
abstract class InstrumentRepositoryPortContractTest {
    protected abstract fun createSubject(): InstrumentRepositoryPort

    private val identity = InstrumentIdentity(listOf(0x41), family = 1, model = 2, version = listOf(1, 0, 0, 0))
    private val first = Instant.fromEpochSeconds(1_000)
    private val later = Instant.fromEpochSeconds(2_000)
    private val piano = Instrument("usb-1", "Piano", identity, firstSeen = first, lastSeen = first)

    @Test
    fun unknownDeviceIsNull() =
        runTest {
            assertNull(createSubject().get("usb-1"))
        }

    @Test
    fun upsertThenGetReturnsTheInstrument() =
        runTest {
            val repository = createSubject()
            repository.upsert(piano)
            assertEquals(piano, repository.get("usb-1"))
        }

    @Test
    fun secondUpsertKeepsFirstSeenAndUpdatesTheRest() =
        runTest {
            val repository = createSubject()
            repository.upsert(piano)
            repository.upsert(Instrument("usb-1", "Renamed", identity, firstSeen = later, lastSeen = later))
            assertEquals(
                Instrument("usb-1", "Renamed", identity, firstSeen = first, lastSeen = later),
                repository.get("usb-1"),
            )
        }

    @Test
    fun upsertWithANullIdentityKeepsTheStoredIdentity() =
        runTest {
            val repository = createSubject()
            repository.upsert(piano)
            repository.upsert(Instrument("usb-1", "Renamed", null, firstSeen = later, lastSeen = later))
            assertEquals(
                Instrument("usb-1", "Renamed", identity, firstSeen = first, lastSeen = later),
                repository.get("usb-1"),
            )
        }

    @Test
    fun upsertWithANewIdentityReplacesTheStoredOne() =
        runTest {
            val repository = createSubject()
            val updated =
                InstrumentIdentity(listOf(0x00, 0x20, 0x33), family = 3, model = 4, version = listOf(2, 0, 0, 0))
            repository.upsert(piano)
            repository.upsert(piano.copy(identity = updated, lastSeen = later))
            assertEquals(piano.copy(identity = updated, lastSeen = later), repository.get("usb-1"))
        }

    @Test
    fun upsertWithANullIdentityOnANewDeviceStoresNoIdentity() =
        runTest {
            val repository = createSubject()
            val silent = Instrument("ble-2", "Silent", null, firstSeen = first, lastSeen = first)
            repository.upsert(silent)
            assertEquals(silent, repository.get("ble-2"))
        }

    @Test
    fun upsertWithAnEarlierFirstSeenKeepsTheEarlierOne() =
        runTest {
            val repository = createSubject()
            val earlier = Instant.fromEpochSeconds(500)
            repository.upsert(piano)
            repository.upsert(piano.copy(firstSeen = earlier, lastSeen = earlier))
            assertEquals(piano.copy(firstSeen = earlier, lastSeen = earlier), repository.get("usb-1"))
        }

    @Test
    fun distinctDevicesAreIndependent() =
        runTest {
            val repository = createSubject()
            val other = Instrument("ble-1", "Other", null, firstSeen = later, lastSeen = later)
            repository.upsert(piano)
            repository.upsert(other)
            assertEquals(piano, repository.get("usb-1"))
            assertEquals(other, repository.get("ble-1"))
        }

    @Test
    fun upsertWithANullIdentityClearsTheStoredIdentityForAnUnstableId() =
        runTest {
            val repository = createSubject()
            val unstable = piano.copy(deviceId = "sys:3")
            repository.upsert(unstable)
            repository.upsert(unstable.copy(name = "Renamed", identity = null, lastSeen = later))
            assertEquals(
                unstable.copy(name = "Renamed", identity = null, lastSeen = later),
                repository.get("sys:3"),
            )
        }

    @Test
    fun upsertWithANewIdentityReplacesTheStoredOneForAnUnstableId() =
        runTest {
            val repository = createSubject()
            val unstable = piano.copy(deviceId = "sys:3")
            val updated =
                InstrumentIdentity(listOf(0x00, 0x20, 0x33), family = 3, model = 4, version = listOf(2, 0, 0, 0))
            repository.upsert(unstable)
            repository.upsert(unstable.copy(identity = updated, lastSeen = later))
            assertEquals(unstable.copy(identity = updated, lastSeen = later), repository.get("sys:3"))
        }

    @Test
    fun aNewPianoHasASustainPedal() =
        runTest {
            val repository = createSubject()
            repository.upsert(piano)
            assertEquals(piano.copy(sustainPedal = true), repository.get("usb-1"))
        }

    @Test
    fun setSustainPedalIsKeptByALaterUpsert() =
        runTest {
            val repository = createSubject()
            repository.upsert(piano)
            repository.setSustainPedal("usb-1", false, later)
            repository.upsert(piano.copy(lastSeen = later))
            assertEquals(piano.copy(lastSeen = later, sustainPedal = false), repository.get("usb-1"))
        }

    @Test
    fun setSustainPedalOnAnUnknownDeviceDoesNothing() =
        runTest {
            val repository = createSubject()
            repository.setSustainPedal("usb-1", false, later)
            assertNull(repository.get("usb-1"))
        }

    @Test
    fun setSustainPedalChangesNothingElse() =
        runTest {
            val repository = createSubject()
            repository.upsert(piano)
            repository.setSustainPedal("usb-1", false, later)
            assertEquals(piano.copy(sustainPedal = false, updatedAt = later), repository.get("usb-1"))
        }

    @Test
    fun latestIsTheMostRecentlySeen() =
        runTest {
            val repository = createSubject()
            val other = Instrument("ble-1", "Other", null, firstSeen = later, lastSeen = later)
            repository.upsert(piano)
            repository.upsert(other)
            assertEquals(other, repository.latest())
            val evenLater = Instant.fromEpochSeconds(3_000)
            repository.upsert(piano.copy(lastSeen = evenLater))
            assertEquals(piano.copy(lastSeen = evenLater), repository.latest())
        }

    @Test
    fun latestBreaksTiesByDeviceId() =
        runTest {
            val repository = createSubject()
            repository.upsert(piano)
            repository.upsert(piano.copy(deviceId = "ble-1"))
            assertEquals(piano.copy(deviceId = "ble-1"), repository.latest())
        }

    @Test
    fun latestOfAnEmptyStoreIsNull() =
        runTest {
            assertNull(createSubject().latest())
        }

    @Test
    fun aReusedUnstableIdDoesntInheritTheOldPianosPedalSetting() =
        runTest {
            val repository = createSubject()
            val unstable = piano.copy(deviceId = "sys:3")
            repository.upsert(unstable)
            repository.setSustainPedal("sys:3", false, later)
            repository.upsert(unstable.copy(lastSeen = later))
            assertEquals(unstable.copy(lastSeen = later), repository.get("sys:3"))
        }

    @Test
    fun aNewPianoStoredWithoutAPedalReadsFalse() =
        runTest {
            val repository = createSubject()
            repository.upsert(piano.copy(sustainPedal = false))
            assertEquals(piano.copy(sustainPedal = false), repository.get("usb-1"))
        }

    @Test
    fun setSustainPedalNeverMovesUpdatedAtBackwards() =
        runTest {
            val repository = createSubject()
            repository.upsert(piano.copy(updatedAt = later))
            repository.setSustainPedal("usb-1", false, first)
            assertEquals(piano.copy(updatedAt = later, sustainPedal = false), repository.get("usb-1"))
        }
}
