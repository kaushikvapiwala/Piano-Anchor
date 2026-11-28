package pianoanchor.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.NoteNames
import pianoanchor.core.model.Settings
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.Strictness
import pianoanchor.core.model.WEEKLY_GOAL_DAYS_RANGE
import pianoanchor.core.model.toProfileName
import pianoanchor.core.ports.ProfileRepositoryPort
import pianoanchor.core.ports.SettingsRepositoryPort

/**
 * The settings screen over [repository]. Each control stores its change at once and the screen shows what the store
 * holds, so a change that couldn't be stored snaps back and raises [SettingsState.storageFailed]. The Learners group
 * shows the active learner of [profiles]: rename, and delete after a confirm (never the last learner).
 */
@Suppress("TooManyFunctions") // One small function per control, as in OnboardingViewModel.
public class SettingsViewModel(
    private val repository: SettingsRepositoryPort,
    private val profiles: ProfileRepositoryPort,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsState())
    public val state: StateFlow<SettingsState> = mutableState.asStateFlow()

    private var collector: Job = follow()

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

    /** Hides the error card. */
    public fun dismissError() {
        mutableState.update { it.copy(storageFailed = false) }
    }

    private fun change(transform: (Settings) -> Settings) {
        viewModelScope.launch {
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
}
