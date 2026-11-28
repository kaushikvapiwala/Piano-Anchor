package pianoanchor.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class ProgressSnapshotTest {
    private val at = Instant.fromEpochSeconds(100)

    @Test
    fun `the snapshot format starts at one`() = assertEquals(1, SNAPSHOT_FORMAT)

    @Test
    fun `a profile and an instrument are updated when created or last seen unless said otherwise`() {
        assertEquals(at, LearnerProfile("p", "Ann", at).updatedAt)
        assertEquals(
            at,
            Instrument("usb-1", "Piano", null, firstSeen = Instant.fromEpochSeconds(1), lastSeen = at).updatedAt,
        )
    }

    @Test
    fun `a snapshot holds its parts`() {
        val profile = LearnerProfile("p", "Ann", at, updatedAt = Instant.fromEpochSeconds(200))
        val data = ProfileData(profile, emptyList(), emptyList(), listOf(SettingEntry("click_on", "true", at)))
        val snapshot =
            ProgressSnapshot(
                SNAPSHOT_FORMAT,
                listOf(data),
                emptyList(),
                listOf(CalibrationEntry("usb-1", -5, at)),
                listOf(Tombstone("q", at)),
            )
        assertEquals(
            "click_on",
            snapshot.profiles
                .single()
                .settings
                .single()
                .key,
        )
        assertEquals(-5, snapshot.calibrations.single().offsetNanos)
        assertEquals("q", snapshot.tombstones.single().profileId)
        assertEquals(snapshot, snapshot.copy())
    }

    @Test
    fun `an unavailable sync names why`() {
        val cause = IllegalStateException("socket closed")
        val failure = SyncUnavailableException(SyncFailure.OFFLINE, "no network", cause)
        assertEquals(SyncFailure.OFFLINE, failure.reason)
        assertEquals("no network", failure.message)
        assertEquals(cause, failure.cause)
        assertEquals(null, SyncUnavailableException(SyncFailure.SIGNED_OUT, "signed out").cause)
    }

    @Test
    fun `the failures a sync can end in`() {
        assertEquals(
            listOf("OFFLINE", "SIGNED_OUT", "REMOTE_FULL", "NEWER_FORMAT", "CLASH", "OTHER"),
            SyncFailure.entries.map { it.name },
        )
        assertEquals(SyncFailure.CLASH, SyncFailure.valueOf("CLASH"))
    }

    @Test
    fun `a replacement holds the snapshot and the states`() {
        val empty = ProgressSnapshot(SNAPSHOT_FORMAT, emptyList(), emptyList(), emptyList(), emptyList())
        val replacement = Replacement(empty, mapOf("p" to emptyList()))
        assertEquals(empty, replacement.snapshot)
        assertEquals(setOf("p"), replacement.states.keys)
        assertEquals(replacement, replacement.copy())
    }
}
