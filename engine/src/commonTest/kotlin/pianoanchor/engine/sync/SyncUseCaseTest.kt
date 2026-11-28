package pianoanchor.engine.sync

import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Rating
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import pianoanchor.engine.Tunables
import pianoanchor.engine.learner.ReviewReplay
import pianoanchor.testing.FakeSnapshotStore
import pianoanchor.testing.FakeSync
import pianoanchor.testing.FakeWallClock
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SyncUseCaseTest {
    private val remote = FakeSync()
    private val clock = FakeWallClock(at(5_000))

    private fun sync(store: FakeSnapshotStore) = SyncUseCase(store, remote, ReviewReplay(), clock)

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
}
