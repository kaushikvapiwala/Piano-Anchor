package pianoanchor.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.ProfileRepositoryPort

/** "Who's practising?" over [profiles]: lists the learners, last active first; a tap makes one active. */
public class ProfilePickerViewModel(
    private val profiles: ProfileRepositoryPort,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProfilePickerState())
    public val state: StateFlow<ProfilePickerState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                profiles.byLastActive.collect { learners -> mutableState.update { it.copy(learners = learners) } }
            } catch (_: StorageUnavailableException) {
                mutableState.update { it.copy(storageFailed = true) }
            }
        }
    }

    /** Makes the learner [id] active; [ProfilePickerState.chosen] turns true once it is stored. */
    public fun choose(id: String) {
        viewModelScope.launch {
            try {
                profiles.setActive(id)
                mutableState.update { it.copy(chosen = true, storageFailed = false) }
            } catch (_: StorageUnavailableException) {
                mutableState.update { it.copy(storageFailed = true) }
            }
        }
    }
}
