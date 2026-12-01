package pianoanchor.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.NoteNames
import pianoanchor.core.model.NoteOn
import pianoanchor.core.model.Settings
import pianoanchor.core.model.SignInResult
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.Strictness
import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import pianoanchor.core.model.WEEKLY_GOAL_DAYS_RANGE
import pianoanchor.core.model.toProfileName
import pianoanchor.core.ports.AccountPort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.core.ports.ProfileRepositoryPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.engine.midi.ready
import pianoanchor.engine.sync.FirstSyncPlan
import pianoanchor.engine.sync.SyncUseCase

/**
 * The settings screen over [repository]. Each control stores its change at once and the screen shows what the store
 * holds, so a change that couldn't be stored snaps back and raises [SettingsState.storageFailed]. The Learners group
 * shows the active learner of [profiles]: rename, and delete after a confirm (never the last learner). The Sync group
 * signs in and out of [account] and runs the first sync through [sync]: after a sign-in it asks "same learner?" for
 * the learners of this phone that Drive doesn't know, then syncs; sync itself runs on its own triggers.
 */
@Suppress("TooManyFunctions") // One small function per control, as in OnboardingViewModel.
public class SettingsViewModel(
    private val repository: SettingsRepositoryPort,
    private val profiles: ProfileRepositoryPort,
    private val account: AccountPort,
    private val sync: SyncUseCase,
    private val input: MidiInputPort,
    private val autoConnect: PianoAutoConnect,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsState(sync = SyncState(available = account.available)))
    public val state: StateFlow<SettingsState> = mutableState.asStateFlow()

    private var collector: Job = follow()
    private var startKeyCapture: Job? = null

    init {
        viewModelScope.launch {
            try {
                combine(profiles.active, profiles.profiles) { active, all -> active to all.size }
                    .collect { (active, count) -> mutableState.update { it.copy(learner = active, learners = count) } }
            } catch (_: StorageUnavailableException) {
                mutableState.update { it.copy(storageFailed = true) }
            }
        }
    }

    init {
        viewModelScope.launch {
            var checked = false
            account.account.collect { signedIn ->
                mutableState.update { it.copy(sync = it.sync.withAccount(signedIn)) }
                // A sign-in whose question was never answered (the app was closed) asks again, once per screen.
                if (signedIn != null && !checked) viewModelScope.launch { checkFirstSync(syncWhenReady = false) }
                checked = checked || signedIn != null
            }
        }
        viewModelScope.launch {
            sync.status.collect { failure ->
                mutableState.update { it.copy(sync = it.sync.copy(paused = failure?.let(::pauseOf))) }
            }
        }
    }

    /** Shows what the store holds from now on; ends, with the error card, if the store can't be read. */
    private fun follow(): Job =
        viewModelScope.launch {
            try {
                repository.settings.collect { stored -> mutableState.update { it.copy(settings = stored) } }
            } catch (_: StorageUnavailableException) {
                mutableState.update { it.copy(storageFailed = true) }
            }
        }

    /** Sets the practice time per day. */
    public fun setDailyBudget(budget: DailyBudget): Unit = change { it.copy(dailyBudget = budget) }

    /** Moves the practice days per week by [by], kept within [WEEKLY_GOAL_DAYS_RANGE]. */
    public fun changeWeeklyGoalDays(by: Int): Unit =
        change { it.copy(weeklyGoalDays = (it.weeklyGoalDays + by).coerceIn(WEEKLY_GOAL_DAYS_RANGE)) }

    /** Turns the metronome click of timed runs on or off. */
    public fun setClickOn(on: Boolean): Unit = change { it.copy(clickOn = on) }

    /** Turns the sustain-pedal tap as "continue" on or off. */
    public fun setPedalControlOn(on: Boolean): Unit = change { it.copy(pedalControlOn = on) }

    /** Captures the first pressed note from the selected piano. */
    public fun captureStartKey() {
        if (startKeyCapture?.isActive == true) return
        val device = autoConnect.state.value.ready
        mutableState.update { it.copy(startKeyNeedsPiano = device == null) }
        if (device == null) return
        startKeyCapture =
            viewModelScope.launch {
                mutableState.update { it.copy(capturingStartKey = true) }
                try {
                    val note =
                        merge(
                            input.events(device).filterIsInstance<NoteOn>().map { it.note.number },
                            autoConnect.state.filter { it.ready != device }.map { null },
                        ).first()
                    if (note != null && autoConnect.state.value.ready == device) save { it.copy(startKey = note) }
                } catch (_: MidiDeviceUnavailableException) {
                    // The piano left while the reader was opening.
                } finally {
                    mutableState.update { it.copy(capturingStartKey = false) }
                }
            }
    }

    /** Closes the capture reader without changing the assignment. */
    public fun cancelStartKey() {
        startKeyCapture?.cancel()
        mutableState.update { it.copy(startKeyNeedsPiano = false) }
    }

    /** Turns the Start key off. */
    public fun clearStartKey() {
        cancelStartKey()
        change { it.copy(startKey = null) }
    }

    /** Sets whether the key strips write note names on the keys; applies from the next screen open. */
    public fun setNoteNames(noteNames: NoteNames): Unit = change { it.copy(noteNames = noteNames) }

    /** Sets how strictly the next run is graded. */
    public fun setStrictness(strictness: Strictness): Unit = change { it.copy(strictness = strictness) }

    /** Turns the daily check for a new version on or off. */
    public fun setUpdateCheckOn(on: Boolean): Unit = change { it.copy(updateCheckOn = on) }

    /** Renames the active learner; a blank or too long [name] is ignored (the dialog doesn't offer it). */
    public fun renameLearner(name: String) {
        val learner = state.value.learner ?: return
        val valid = runCatching { name.toProfileName() }.getOrNull() ?: return
        viewModelScope.launch {
            try {
                profiles.rename(learner.id, valid)
            } catch (_: StorageUnavailableException) {
                mutableState.update { it.copy(storageFailed = true) }
            }
        }
    }

    /** Asks "Delete <name>?"; ignored for the last learner. */
    public fun requestDeleteLearner() {
        if (state.value.canDeleteLearner) mutableState.update { it.copy(confirmingDelete = true) }
    }

    /** Closes the confirm without deleting. */
    public fun cancelDeleteLearner() {
        mutableState.update { it.copy(confirmingDelete = false) }
    }

    /** Deletes the active learner and their progress once the confirm is open; sets [SettingsState.learnerDeleted]. */
    public fun confirmDeleteLearner() {
        val current = state.value
        if (!current.confirmingDelete) return
        val learner = checkNotNull(current.learner) { "a confirm is only open for an active learner" }
        viewModelScope.launch {
            try {
                profiles.delete(learner.id)
                mutableState.update {
                    it.copy(confirmingDelete = false, learnerDeleted = true, learners = it.learners - 1)
                }
            } catch (_: StorageUnavailableException) {
                mutableState.update { it.copy(confirmingDelete = false, storageFailed = true) }
            }
        }
    }

    /** Signs in with Google (the consent screen); after it, asks "same learner?" if needed, then syncs. */
    public fun signIn() {
        viewModelScope.launch {
            when (account.signIn()) {
                is SignInResult.Signed -> {
                    mutableState.update { it.copy(sync = it.sync.copy(signInFailed = false)) }
                    checkFirstSync(syncWhenReady = true)
                }

                SignInResult.Cancelled -> {
                    // The learner backed out: the row stays as it was.
                }

                SignInResult.Unavailable -> {
                    mutableState.update { it.copy(sync = it.sync.copy(available = false)) }
                }

                is SignInResult.Failed -> {
                    mutableState.update { it.copy(sync = it.sync.copy(signInFailed = true)) }
                }
            }
        }
    }

    /**
     * Reads what Drive holds and, when learners of this phone are not in it, opens the "same learner?" dialog. With
     * [syncWhenReady] and nothing to ask, syncs at once. A remote that can't be read stays silent: sync retries on
     * its own.
     */
    private suspend fun checkFirstSync(syncWhenReady: Boolean) {
        try {
            val plan = sync.planFirstSync()
            if (plan is FirstSyncPlan.Ask) {
                setSync { it.copy(matching = MatchDialog(plan.remote, plan.proposals)) }
            } else if (plan == FirstSyncPlan.SyncNow && syncWhenReady) {
                sync.sync()
            }
        } catch (_: StorageUnavailableException) {
            mutableState.update { it.copy(storageFailed = true) }
        }
    }

    /**
     * Chooses the Drive learner [remoteId] (null: "A new learner") for the learner [localId] in the open dialog. A
     * Drive learner is one learner's, so choosing it takes it from the row that had it.
     */
    public fun chooseMatch(
        localId: String,
        remoteId: String?,
    ) {
        val dialog = state.value.sync.matching ?: return
        val chosen = remoteId?.let { id -> dialog.remote.firstOrNull { it.id == id } ?: return }
        val rows =
            dialog.rows.map { row ->
                when {
                    row.local.id == localId -> row.copy(remote = chosen)
                    chosen != null && row.remote?.id == chosen.id -> row.copy(remote = null)
                    else -> row
                }
            }
        setSync { it.copy(matching = dialog.copy(rows = rows)) }
    }

    /** "Continue" in the dialog: gives matched learners their Drive learner's id, then syncs. */
    public fun confirmMatches() {
        val dialog = state.value.sync.matching ?: return
        setSync { it.copy(matching = null) }
        viewModelScope.launch {
            try {
                sync.firstSync(dialog.rows)
            } catch (_: StorageUnavailableException) {
                mutableState.update { it.copy(storageFailed = true) }
            }
        }
    }

    /** "Cancel" in the dialog: signs out again and changes nothing. */
    public fun cancelMatches() {
        setSync { it.copy(matching = null) }
        viewModelScope.launch { account.signOut() }
    }

    /** Asks "Sign out?". */
    public fun requestSignOut() {
        setSync { it.copy(confirmingSignOut = true) }
    }

    /** Closes the sign-out confirm. */
    public fun cancelSignOut() {
        setSync { it.copy(confirmingSignOut = false) }
    }

    /** Signs out once the confirm is open; progress stays on the phone and in Drive. */
    public fun confirmSignOut() {
        if (!state.value.sync.confirmingSignOut) return
        setSync { it.copy(confirmingSignOut = false) }
        viewModelScope.launch { account.signOut() }
    }

    /** Asks "Delete every learner's progress from Google Drive?". */
    public fun requestDeleteRemote() {
        setSync { it.copy(confirmingDeleteRemote = true, deleteOffline = false) }
    }

    /** Closes the delete confirm. */
    public fun cancelDeleteRemote() {
        setSync { it.copy(confirmingDeleteRemote = false) }
    }

    /**
     * Deletes the Drive copy once the confirm is open, then signs out; the phone keeps its data. When Drive can't be
     * reached nothing changes and [SyncState.deleteOffline] says to connect first.
     */
    public fun confirmDeleteRemote() {
        if (!state.value.sync.confirmingDeleteRemote) return
        viewModelScope.launch {
            try {
                sync.deleteRemote()
                account.signOut()
                setSync { it.copy(confirmingDeleteRemote = false) }
            } catch (_: SyncUnavailableException) {
                setSync { it.copy(confirmingDeleteRemote = false, deleteOffline = true) }
            }
        }
    }

    private fun setSync(change: (SyncState) -> SyncState) {
        mutableState.update { it.copy(sync = change(it.sync)) }
    }

    /** Hides the error card. */
    public fun dismissError() {
        mutableState.update { it.copy(storageFailed = false) }
    }

    private fun change(transform: (Settings) -> Settings) {
        viewModelScope.launch { save(transform) }
    }

    private suspend fun save(transform: (Settings) -> Settings) {
        try {
            repository.update(transform)
            mutableState.update { it.copy(storageFailed = false) }
            // A failed read ended the collector: the store works again, so follow it again.
            if (!collector.isActive) collector = follow()
        } catch (_: StorageUnavailableException) {
            mutableState.update { it.copy(storageFailed = true) }
        }
    }
}

/** The reasons only the learner can fix; every other failure is silent and retried. */
private fun pauseOf(failure: SyncFailure): SyncPause? =
    when (failure) {
        SyncFailure.SIGNED_OUT -> SyncPause.SIGN_IN_AGAIN
        SyncFailure.REMOTE_FULL -> SyncPause.DRIVE_FULL
        SyncFailure.NEWER_FORMAT -> SyncPause.UPDATE_APP
        SyncFailure.OFFLINE, SyncFailure.CLASH, SyncFailure.OTHER -> null
    }

/** [this] for the account that is signed in now; signing out closes whatever was open for the old one. */
private fun SyncState.withAccount(signedIn: GoogleAccount?): SyncState =
    if (signedIn == null) {
        SyncState(available = available)
    } else {
        copy(account = signedIn)
    }
