package pianoanchor.feature.today

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.RunMode
import pianoanchor.engine.content.Skills
import pianoanchor.engine.session.Card
import pianoanchor.engine.session.SessionStep
import pianoanchor.feature.today.resources.Res
import pianoanchor.feature.today.resources.session_step_c_arpeggio_check
import pianoanchor.feature.today.resources.session_step_chord_change_check
import pianoanchor.feature.today.resources.session_step_chord_symbols_check
import pianoanchor.feature.today.resources.session_step_ear
import pianoanchor.feature.today.resources.session_step_key_of_d_check
import pianoanchor.feature.today.resources.session_step_learn
import pianoanchor.feature.today.resources.session_step_ledger_check
import pianoanchor.feature.today.resources.session_step_memory
import pianoanchor.feature.today.resources.session_step_play_along
import pianoanchor.feature.today.resources.session_step_practise
import pianoanchor.feature.today.resources.session_step_sight
import pianoanchor.feature.today.resources.session_step_skill_check
import pianoanchor.feature.today.resources.session_step_steady_left_check
import pianoanchor.feature.today.resources.session_step_warm_up_cold
import pianoanchor.feature.today.resources.session_step_warm_up_quizzes

/** The title of [step]: its kind and what it is about ("Learn: Middle C"). */
@Composable
internal fun stepTitle(step: SessionStep): String =
    when (val card = step.card) {
        is Card.SkillCheck -> {
            stringResource(skillCheckLabel(card.skillId))
        }

        is Card.ColdOpen -> {
            stringResource(Res.string.session_step_warm_up_cold, card.skill.title)
        }

        is Card.Quizzes -> {
            stringResource(Res.string.session_step_warm_up_quizzes)
        }

        is Card.Lesson -> {
            stringResource(Res.string.session_step_learn, card.skill.title)
        }

        is Card.Song -> {
            val along = step is SessionStep.PlayAlong
            val kind =
                when {
                    along -> Res.string.session_step_play_along
                    card.mode == RunMode.MEMORY -> Res.string.session_step_memory
                    else -> Res.string.session_step_practise
                }
            stringResource(kind, card.passage.title)
        }

        is Card.Ear -> {
            stringResource(Res.string.session_step_ear)
        }

        is Card.SightReading -> {
            stringResource(Res.string.session_step_sight)
        }
    }

private fun skillCheckLabel(skillId: String): StringResource =
    when (skillId) {
        Skills.HANDS_TOGETHER_HELD.id -> Res.string.session_step_steady_left_check
        Skills.G_AND_F_CHORDS.id -> Res.string.session_step_chord_change_check
        Skills.HIGH_LEDGER_NOTES.id -> Res.string.session_step_ledger_check
        Skills.CHORD_SYMBOLS.id -> Res.string.session_step_chord_symbols_check
        Skills.C_ARPEGGIO.id -> Res.string.session_step_c_arpeggio_check
        Skills.KEY_OF_D.id -> Res.string.session_step_key_of_d_check
        else -> Res.string.session_step_skill_check
    }
