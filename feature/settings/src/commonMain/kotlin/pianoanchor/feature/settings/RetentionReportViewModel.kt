package pianoanchor.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.engine.learner.LearnerModel

/**
 * The retention report screen over [learner]: loads the predicted-versus-observed recall summary on creation and again
 * on [retry]. A store that can't be read sets [RetentionReportState.storageFailed].
 */
public class RetentionReportViewModel(
    private val learner: LearnerModel,
) : ViewModel() {
    private val mutableState = MutableStateFlow(RetentionReportState())
    public val state: StateFlow<RetentionReportState> = mutableState.asStateFlow()

    private var load: Job = load()

    /** Loads the report again, e.g. after a failed read. */
    public fun retry() {
        load.cancel()
        load = load()
    }

    private fun load(): Job =
        viewModelScope.launch {
            mutableState.value =
                try {
                    RetentionReportState(summary = learner.retentionSummary())
                } catch (_: StorageUnavailableException) {
                    RetentionReportState(storageFailed = true)
                }
        }
}
