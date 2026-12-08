package pianoanchor.engine.onboarding

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.NoteOn
import kotlin.test.Test
import kotlin.test.assertEquals

class EchoProgressTest {
    private fun on(n: Int) = NoteOn(timestampNanos = 0, channel = 0, note = MidiNote(n), velocity = 80)

    @Test fun `nothing played is zero`() = assertEquals(EchoProgress(0), echoProgress(emptyList()))

    @Test fun `C then E is two`() = assertEquals(EchoProgress(2), echoProgress(listOf(on(60), on(64))))

    @Test fun `any octave counts`() = assertEquals(EchoProgress(3), echoProgress(listOf(on(48), on(76), on(67))))

    @Test fun `one stray before C is allowed`() = assertEquals(EchoProgress(1), echoProgress(listOf(on(62), on(60))))

    @Test fun `a lone stray is not yet wrong`() = assertEquals(EchoProgress(0), echoProgress(listOf(on(62))))

    @Test fun `A instead of G is named`() =
        assertEquals(EchoProgress(0, wrong = MidiNote(69), expected = 7), echoProgress(listOf(on(60), on(64), on(69))))

    @Test fun `two strays break the attempt at C`() =
        assertEquals(EchoProgress(0, wrong = MidiNote(62), expected = 0), echoProgress(listOf(on(62), on(61))))

    @Test fun `notes after G keep it complete`() =
        assertEquals(EchoProgress(3), echoProgress(listOf(on(60), on(64), on(67), on(61))))
}
