package pianoanchor.engine.content

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

class FingeringCoverageTest {
    private val passages =
        listOf(
            UNIT_0,
            UNIT_1,
            UNIT_2,
            UNIT_3,
            UNIT_4,
            UNIT_5,
            UNIT_6,
            UNIT_7,
            UNIT_8,
            UNIT_9,
            UNIT_10,
            UNIT_11,
            UNIT_12,
            UNIT_13,
            UNIT_14,
            UNIT_15,
            UNIT_16,
            MORE_SONGS_UNIT,
        ).flatMap { it.passages }

    @Test
    fun everyNoteOfTheFingeredUnitsHasAFingerFromOneToFive() {
        for (passage in passages) {
            for (note in passage.steps.flatMap { it.notes }) {
                val finger = note.finger
                assertTrue(finger != null && finger in 1..5, "${passage.id}: ${note.pitch.name} has finger $finger")
            }
        }
    }

    @Test
    fun neighbouringKeysInOneHandNeverShareAFinger() {
        for (passage in passages) {
            val notes = passage.steps.flatMap { step -> step.notes.sortedBy { it.pitch.number } }
            for (hand in notes.partition { it.pitch.number < RIGHT_HAND_FROM }.toList()) {
                for ((a, b) in hand.zipWithNext()) {
                    val apart = abs(a.pitch.number - b.pitch.number)
                    assertTrue(
                        apart !in 1..2 || a.finger != b.finger,
                        "${passage.id}: ${a.pitch.name} then ${b.pitch.name} both use finger ${a.finger}",
                    )
                }
            }
        }
    }
}

private const val RIGHT_HAND_FROM = 60
