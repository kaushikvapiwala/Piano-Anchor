package pianoanchor.engine.sync

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Rating
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import pianoanchor.core.model.Tombstone
import pianoanchor.engine.Tunables
import pianoanchor.engine.learner.ReviewReplay
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeSnapshotStore
import pianoanchor.testing.FakeSync
import pianoanchor.testing.FakeWallClock
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncUseCaseTest {
    private val remote = FakeSync()
    private val clock = FakeWallClock(at(5_000))

    private val settings = FakeSettingsRepository()

    private fun sync(store: FakeSnapshotStore) = SyncUseCase(store, remote, ReviewReplay(), clock, settings)

    private val phoneA =
        snapshot(
            profileData("p", attempts = listOf(attempt("a1")), reviews = listOf(review("s", "a1"))),
            instruments = listOf(piano("usb-1")),
        )
    private val phoneB =
        snapshot(
            profileData("p", attempts = listOf(attempt("a2", startedAt = 2_000)), reviews = listOf(review("t", "a2"))),
        )

    private fun remoteSnapshot(): ProgressSnapshot = SnapshotCodec.decode(assertNotNull(remote.stored))

    @Test
    fun `first sync uploads local`() =
        runTest {
            val store = FakeSnapshotStore(phoneA)
            assertEquals(SyncResult.Synced(at(5_000)), sync(store).sync())
            assertEquals(SnapshotMerge.sorted(phoneA), remoteSnapshot())
            assertEquals(SnapshotMerge.sorted(phoneA), store.export())
        }

    @Test
    fun `second phone gets the first phone's data merged`() =
        runTest {
            val storeA = FakeSnapshotStore(phoneA)
            sync(storeA).sync()
            val storeB = FakeSnapshotStore(phoneB)
            assertEquals(SyncResult.Synced(at(5_000)), sync(storeB).sync())
            val merged = SnapshotMerge.merge(phoneA, phoneB)
            assertEquals(merged, storeB.export())
            assertEquals(merged, remoteSnapshot())
            // Phone A syncs again and gets phone B's attempt.
            sync(storeA).sync()
            assertEquals(merged, storeA.export())
        }

    @Test
    fun `version clash re-reads and merges`() =
        runTest {
            val store = FakeSnapshotStore(phoneA)
            sync(store).sync()
            var once = true
            remote.beforeWrite = {
                if (once) {
                    once = false
                    remote.put(SnapshotCodec.encode(phoneB))
                }
            }
            assertEquals(SyncResult.Synced(at(5_000)), sync(store).sync())
            assertEquals(3, remote.writeCalls)
            val merged = SnapshotMerge.merge(phoneA, phoneB)
            assertEquals(merged, remoteSnapshot())
            assertEquals(merged, store.export())
        }

    @Test
    fun `clash retries stop at three with Failed CLASH`() =
        runTest {
            val store = FakeSnapshotStore(phoneA)
            remote.beforeWrite = { remote.put(SnapshotCodec.encode(phoneB)) }
            assertEquals(SyncResult.Failed(SyncFailure.CLASH), sync(store).sync())
            assertEquals(Tunables.SYNC_MAX_CLASH_RETRIES + 1, remote.writeCalls)
            assertEquals(0, store.replaceCount)
            assertEquals(SnapshotMerge.sorted(phoneA), store.export())
        }

    @Test
    fun `remote write failure leaves local untouched`() =
        runTest {
            val store = FakeSnapshotStore(phoneA)
            remote.put(SnapshotCodec.encode(phoneB))
            val before = remote.stored
            remote.beforeWrite = { throw SyncUnavailableException(SyncFailure.REMOTE_FULL, "the Drive is full") }
            assertEquals(SyncResult.Failed(SyncFailure.REMOTE_FULL), sync(store).sync())
            assertEquals(1, remote.writeCalls)
            assertEquals(0, store.replaceCount)
            assertEquals(SnapshotMerge.sorted(phoneA), store.export())
            assertContentEquals(before, remote.stored)
        }

    @Test
    fun `an unreachable remote fails with its reason and touches nothing`() =
        runTest {
            val store = FakeSnapshotStore(phoneA)
            remote.failWith = SyncFailure.OFFLINE
            assertEquals(SyncResult.Failed(SyncFailure.OFFLINE), sync(store).sync())
            remote.failWith = SyncFailure.SIGNED_OUT
            assertEquals(SyncResult.Failed(SyncFailure.SIGNED_OUT), sync(store).sync())
            assertEquals(0, store.replaceCount)
            assertNull(remote.stored)
            assertEquals(SnapshotMerge.sorted(phoneA), store.export())
        }

    @Test
    fun `bad remote JSON fails without overwriting`() =
        runTest {
            settings.update { it.copy(firstSyncDone = true) } // Past the first sync, the merge round reads the remote.
            val store = FakeSnapshotStore(phoneA)
            val garbage = "{ not json".encodeToByteArray()
            remote.put(garbage)
            assertEquals(SyncResult.Failed(SyncFailure.OTHER), sync(store).sync())
            assertContentEquals(garbage, remote.stored)
            assertEquals(0, store.replaceCount)
            // Valid JSON that is not a snapshot, and one with a field the model refuses.
            val noFormat = "{}".encodeToByteArray()
            remote.put(noFormat)
            assertEquals(SyncResult.Failed(SyncFailure.OTHER), sync(store).sync())
            remote.put(
                SnapshotCodec
                    .encode(
                        phoneA,
                    ).decodeToString()
                    .replace("\"accuracy\":1.0", "\"accuracy\":7.0")
                    .encodeToByteArray(),
            )
            assertEquals(SyncResult.Failed(SyncFailure.OTHER), sync(store).sync())
            assertEquals(0, store.replaceCount)
        }

    @Test
    fun `newer remote format fails and touches nothing`() =
        runTest {
            settings.update { it.copy(firstSyncDone = true) } // Past the first sync, the merge round reads the remote.
            val store = FakeSnapshotStore(phoneA)
            val newer = """{"format":${SNAPSHOT_FORMAT + 1},"somethingNew":[]}""".encodeToByteArray()
            remote.put(newer)
            assertEquals(SyncResult.Failed(SyncFailure.NEWER_FORMAT), sync(store).sync())
            assertContentEquals(newer, remote.stored)
            assertEquals(0, store.replaceCount)
            assertEquals(0, remote.writeCalls)
        }

    @Test
    fun `states rebuilt after merge`() =
        runTest {
            val first =
                snapshot(
                    profileData(
                        "p",
                        attempts = listOf(attempt("a1")),
                        reviews = listOf(review("s", "a1", day = 1, rating = Rating.GOOD)),
                    ),
                )
            val second =
                snapshot(
                    profileData(
                        "p",
                        attempts = listOf(attempt("a2", startedAt = 2_000)),
                        reviews = listOf(review("s", "a2", day = 5, rating = Rating.GOOD)),
                        settings = emptyList(),
                    ),
                    profileData("q"),
                )
            sync(FakeSnapshotStore(first)).sync()
            val store = FakeSnapshotStore(second)
            sync(store).sync()
            val replay = ReviewReplay()
            val states = store.states
            assertEquals(setOf("p", "q"), states.keys)
            assertEquals(
                replay.statesOf(listOf(review("s", "a1", day = 1), review("s", "a2", day = 5))),
                states.getValue("p"),
            )
            assertEquals(emptyList(), states.getValue("q"))
        }

    @Test
    fun `a run saved during sync survives`() =
        runTest {
            val store = FakeSnapshotStore(phoneA)
            val run = attempt("a-late", startedAt = 3_000)
            val lateReview = review("late", "a-late", day = 9)
            remote.beforeWrite = { store.saveRun("p", run, lateReview) }
            assertEquals(SyncResult.Synced(at(5_000)), sync(store).sync())
            val local = store.export().profiles.single()
            assertEquals(listOf("a1", "a-late"), local.attempts.map { it.id }.sortedDescending())
            assertEquals(setOf("s", "late"), local.reviews.map { it.skillId }.toSet())
            assertEquals(
                setOf("s", "late"),
                store.states
                    .getValue("p")
                    .map { it.skillId }
                    .toSet(),
            )
            // The next sync carries it to the remote.
            remote.beforeWrite = {}
            sync(store).sync()
            assertEquals(
                setOf("a1", "a-late"),
                remoteSnapshot()
                    .profiles
                    .single()
                    .attempts
                    .map { it.id }
                    .toSet(),
            )
        }

    @Test
    fun `a storage failure of the store is thrown`() =
        runTest {
            val store = FakeSnapshotStore(phoneA)
            store.failing = true
            assertFailsWith<StorageUnavailableException> { sync(store).sync() }
        }

    // The remote holds learner "drive" (named Ann) with one run; this phone has "local" (also Ann) with another.
    private val driveAnn =
        snapshot(
            profileData("drive", name = "Ann", attempts = listOf(attempt("d1")), reviews = listOf(review("s", "d1"))),
        )
    private val phoneAnn =
        snapshot(
            profileData(
                "local",
                name = "Ann",
                attempts = listOf(attempt("l1", startedAt = 2_000)),
                reviews = listOf(review("t", "l1")),
            ),
            profileData("other", name = "Zed"),
        )

    private fun plant(snapshot: ProgressSnapshot) = remote.put(SnapshotCodec.encode(snapshot))

    @Test
    fun `plan is sync now without a remote file or when every learner is in Drive`() =
        runTest {
            val store = FakeSnapshotStore(phoneA)
            assertEquals(FirstSyncPlan.SyncNow, sync(store).planFirstSync())
            plant(phoneB)
            assertEquals(FirstSyncPlan.SyncNow, sync(store).planFirstSync())
        }

    @Test
    fun `plan asks about learners not in Drive and offers the Drive learners`() =
        runTest {
            plant(driveAnn)
            val plan = sync(FakeSnapshotStore(phoneAnn)).planFirstSync()
            val ask = assertIs<FirstSyncPlan.Ask>(plan)
            assertEquals(listOf("drive"), ask.remote.map { it.id })
            assertEquals(listOf("local", "other"), ask.proposals.map { it.local.id })
            assertEquals(listOf("drive", null), ask.proposals.map { it.remote?.id })
        }

    @Test
    fun `plan leaves out learners deleted in Drive and Drive learners already on the phone`() =
        runTest {
            plant(
                snapshot(
                    profileData("drive", name = "Ann"),
                    profileData("other", name = "Zed"),
                    tombstones = listOf(Tombstone("local", at(500))),
                ),
            )
            val store = FakeSnapshotStore(phoneAnn)
            assertEquals(FirstSyncPlan.SyncNow, sync(store).planFirstSync())
            // A learner changed after the deletion is back, so it is asked about again.
            plant(snapshot(profileData("drive", name = "Ann"), tombstones = listOf(Tombstone("local", at(50)))))
            assertIs<FirstSyncPlan.Ask>(sync(store).planFirstSync())
            plant(snapshot(profileData("drive", name = "Ann"), profileData("other", name = "Zed")))
            val ask = assertIs<FirstSyncPlan.Ask>(sync(store).planFirstSync())
            assertEquals(listOf("local"), ask.proposals.map { it.local.id })
            assertEquals(listOf("drive"), ask.remote.map { it.id })
        }

    @Test
    fun `plan never asks again once a sync happened`() =
        runTest {
            plant(driveAnn)
            settings.update { it.copy(firstSyncDone = true) }
            assertEquals(FirstSyncPlan.SyncNow, sync(FakeSnapshotStore(phoneAnn)).planFirstSync())
        }

    @Test
    fun `plan reports why the remote can't be read`() =
        runTest {
            val store = FakeSnapshotStore(phoneAnn)
            remote.failWith = SyncFailure.OFFLINE
            assertEquals(FirstSyncPlan.Failed(SyncFailure.OFFLINE), sync(store).planFirstSync())
            remote.failWith = null
            remote.put("{ not json".encodeToByteArray())
            assertEquals(FirstSyncPlan.Failed(SyncFailure.OTHER), sync(store).planFirstSync())
            plant(snapshot(format = SNAPSHOT_FORMAT + 1))
            assertEquals(FirstSyncPlan.Failed(SyncFailure.NEWER_FORMAT), sync(store).planFirstSync())
        }

    @Test
    fun `sync waits for the answer while a first sync would need one`() =
        runTest {
            plant(driveAnn)
            val store = FakeSnapshotStore(phoneAnn)
            val useCase = sync(store)
            assertEquals(SyncResult.Waiting, useCase.sync())
            assertEquals(0, remote.writeCalls)
            assertEquals(0, store.replaceCount)
            assertNull(useCase.status.value)
        }

    @Test
    fun `sync that cannot read the remote in the first round fails with its reason`() =
        runTest {
            remote.failWith = SyncFailure.SIGNED_OUT
            val useCase = sync(FakeSnapshotStore(phoneAnn))
            assertEquals(SyncResult.Failed(SyncFailure.SIGNED_OUT), useCase.sync())
            assertEquals(SyncFailure.SIGNED_OUT, useCase.status.value)
        }

    @Test
    fun `firstSync rekeys matched learners then merges their runs and reviews`() =
        runTest {
            plant(driveAnn)
            val store = FakeSnapshotStore(phoneAnn)
            val useCase = sync(store)
            val ask = assertIs<FirstSyncPlan.Ask>(useCase.planFirstSync())
            assertEquals(SyncResult.Synced(at(5_000)), useCase.firstSync(ask.proposals))
            val merged = store.export()
            val ann = merged.profiles.single { it.profile.id == "drive" }
            assertEquals(listOf("d1", "l1"), ann.attempts.map { it.id })
            assertEquals(listOf("s", "t"), ann.reviews.map { it.skillId })
            assertEquals(listOf("drive", "other"), merged.profiles.map { it.profile.id })
            assertEquals(merged, remoteSnapshot())
            assertTrue(settings.settings.first().firstSyncDone)
            // The phone is done asking: a plain sync runs.
            assertEquals(SyncResult.Synced(at(5_000)), useCase.sync())
        }

    @Test
    fun `unmatched learner stays separate`() =
        runTest {
            plant(driveAnn)
            val store = FakeSnapshotStore(phoneAnn)
            val useCase = sync(store)
            val ask = assertIs<FirstSyncPlan.Ask>(useCase.planFirstSync())
            useCase.firstSync(ask.proposals.map { it.copy(remote = null) })
            assertEquals(listOf("drive", "local", "other"), store.export().profiles.map { it.profile.id })
        }

    @Test
    fun `firstSync skips a match that would collide`() =
        runTest {
            plant(driveAnn)
            val store = FakeSnapshotStore(phoneAnn)
            val local = phoneAnn.profiles.map { it.profile }
            val drive = driveAnn.profiles.single().profile
            // Two locals claiming one Drive learner, a match onto a learner already here and one for a stranger.
            val matches =
                listOf(
                    MatchProposal(local[0], drive),
                    MatchProposal(local[1], drive),
                    MatchProposal(local[1], local[0]),
                    MatchProposal(LearnerProfile("ghost", "Ghost", at(10)), drive),
                )
            sync(store).firstSync(matches)
            assertEquals(listOf("drive", "other"), store.export().profiles.map { it.profile.id })
        }

    @Test
    fun `firstSync that fails keeps the rekey and reports the failure`() =
        runTest {
            plant(driveAnn)
            val store = FakeSnapshotStore(phoneAnn)
            val useCase = sync(store)
            val ask = assertIs<FirstSyncPlan.Ask>(useCase.planFirstSync())
            remote.failWith = SyncFailure.OFFLINE
            assertEquals(SyncResult.Failed(SyncFailure.OFFLINE), useCase.firstSync(ask.proposals))
            assertEquals(false, settings.settings.first().firstSyncDone)
            assertEquals(SyncFailure.OFFLINE, useCase.status.value)
        }

    @Test
    fun `status follows the last sync`() =
        runTest {
            val useCase = sync(FakeSnapshotStore(phoneA))
            assertNull(useCase.status.value)
            remote.failWith = SyncFailure.REMOTE_FULL
            useCase.sync()
            assertEquals(SyncFailure.REMOTE_FULL, useCase.status.value)
            remote.failWith = null
            useCase.sync()
            assertNull(useCase.status.value)
        }

    @Test
    fun `deleteRemote leaves local data`() =
        runTest {
            val store = FakeSnapshotStore(phoneA)
            val useCase = sync(store)
            useCase.sync()
            useCase.deleteRemote()
            assertNull(remote.stored)
            assertEquals(SnapshotMerge.sorted(phoneA), store.export())
            assertNull(useCase.status.value)
        }

    @Test
    fun `deleteRemote throws when the remote can't be reached`() =
        runTest {
            remote.failWith = SyncFailure.OFFLINE
            assertFailsWith<SyncUnavailableException> { sync(FakeSnapshotStore(phoneA)).deleteRemote() }
        }
}
