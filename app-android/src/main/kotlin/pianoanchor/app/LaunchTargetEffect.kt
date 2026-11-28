package pianoanchor.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.ProfileRepositoryPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.feature.today.LaunchTarget
import pianoanchor.feature.today.launchTarget

/**
 * Reads once where the app opens (see [launchTarget]) and tells [onResolved]. Learner data is read only when there is
 * a learner: a fresh install has none until the onboarding's name step creates one. An unreadable store counts as
 * finished, so Today shows its own error card.
 */
@Composable
fun LaunchTargetEffect(
    askWho: Boolean,
    onResolved: (LaunchTarget) -> Unit,
) {
    val profiles = koinInject<ProfileRepositoryPort>()
    val settings = koinInject<SettingsRepositoryPort>()
    LaunchedEffect(Unit) {
        onResolved(
            try {
                val learners = profiles.profiles.first().size
                val onboarded = learners > 0 && settings.settings.first().onboarded
                launchTarget(learners, onboarded, askWho)
            } catch (_: StorageUnavailableException) {
                LaunchTarget.TODAY
            },
        )
    }
}
