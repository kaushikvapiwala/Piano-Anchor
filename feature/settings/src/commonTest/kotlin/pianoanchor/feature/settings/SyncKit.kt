package pianoanchor.feature.settings

import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.ProfileData
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.core.ports.ProfileRepositoryPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.engine.learner.ReviewReplay
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.engine.sync.SnapshotCodec
import pianoanchor.engine.sync.SyncUseCase
import pianoanchor.testing.FakeAccount
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeSnapshotStore
import pianoanchor.testing.FakeSync
import pianoanchor.testing.FakeWallClock
import kotlin.time.Instant

/** The sync side of a settings test: fakes behind a real [SyncUseCase], for a [SettingsViewModel]. */
internal class SyncKit(
    val settings: SettingsRepositoryPort = FakeSettingsRepository(),
    val account: FakeAccount = FakeAccount(),
    localLearners: List<LearnerProfile> = emptyList(),
) {
    val remote = FakeSync()
    val store = FakeSnapshotStore(snapshotOf(localLearners))
    val useCase = SyncUseCase(store, remote, ReviewReplay(), FakeWallClock(Instant.fromEpochSeconds(5_000)), settings)

    fun viewModel(
        profiles: ProfileRepositoryPort,
        piano: FakePiano = FakePiano(),
        autoConnect: PianoAutoConnect = PianoAutoConnect(piano, piano, settings),
    ) = SettingsViewModel(settings, profiles, account, useCase, piano, autoConnect)

    /** Puts a remote file holding [learners] there, as another phone's sync would. */
    fun driveHolds(vararg learners: LearnerProfile) = remote.put(SnapshotCodec.encode(snapshotOf(learners.toList())))
}

internal fun learner(
    id: String,
    name: String,
) = LearnerProfile(id, name, Instant.fromEpochSeconds(10))

private fun snapshotOf(learners: List<LearnerProfile>) =
    ProgressSnapshot(
        SNAPSHOT_FORMAT,
        learners.map { ProfileData(it, emptyList(), emptyList(), emptyList()) },
        emptyList(),
        emptyList(),
        emptyList(),
    )
