package pianoanchor.engine.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.testing.richSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SnapshotCodecTest {
    private val rich = richSnapshot()
    private val text = SnapshotCodec.encode(rich).decodeToString()

    @Test
    fun `encode then decode round-trips every part`() {
        assertEquals(rich, SnapshotCodec.decode(SnapshotCodec.encode(rich)))
    }

    @Test
    fun `an instrument's sustainPedal round-trips`() {
        val noPedal = snapshot(instruments = listOf(piano("usb-1").copy(sustainPedal = false)))
        assertEquals(
            false,
            SnapshotCodec
                .decode(SnapshotCodec.encode(noPedal))
                .instruments
                .single()
                .sustainPedal,
        )
    }

    @Test
    fun `an attempt's pedalPresses round-trips`() {
        val pressed = snapshot(profileData("p", attempts = listOf(attempt("a1").copy(pedalPresses = 2))))
        val decoded = SnapshotCodec.decode(SnapshotCodec.encode(pressed))
        assertEquals(
            2,
            decoded.profiles
                .single()
                .attempts
                .single()
                .pedalPresses,
        )
    }

    @Test
    fun `equal snapshots give equal bytes whatever the order of a set`() {
        val a =
            snapshot(
                profileData("p", attempts = listOf(attempt("a1", missing = linkedSetOf(MidiNote(64), MidiNote(60))))),
            )
        val b =
            snapshot(
                profileData("p", attempts = listOf(attempt("a1", missing = linkedSetOf(MidiNote(60), MidiNote(64))))),
            )
        assertEquals(a, b)
        assertEquals(a.bytes(), b.bytes())
        assertTrue(a.bytes().contains("\"missing\":[60,64]"))
    }

    @Test
    fun `decode refuses a snapshot that lacks any field`() {
        val root = Json.parseToJsonElement(text)
        var removed = 0
        forEachKey(root) { without ->
            removed++
            assertFailsWith<IllegalArgumentException> { SnapshotCodec.decode(without.toString().encodeToByteArray()) }
        }
        assertTrue(removed > 100, "every field of every part was removed once ($removed)")
    }

    @Test
    fun `decode refuses what the model refuses`() {
        listOf(
            "\"accuracy\":0.75" to "\"accuracy\":7.5",
            "\"band\":\"GOOD\"" to "\"band\":\"BAD\"",
            "\"startedAt\":\"1970-01-01T00:00:05Z\"" to "\"startedAt\":\"yesterday\"",
            "\"day\":\"2026-11-20\"" to "\"day\":\"2026-13-40\"",
            "\"type\":\"wrong_note\"" to "\"type\":\"nonsense\"",
        ).forEach { (from, to) ->
            assertTrue(from in text, from)
            assertFailsWith<IllegalArgumentException> {
                SnapshotCodec.decode(
                    text.replace(from, to).encodeToByteArray(),
                )
            }
        }
    }

    @Test
    fun `decode refuses what is not a snapshot`() {
        listOf("", "{ not json", "[]", "{}", "{\"format\":\"one\"}").forEach {
            assertFailsWith<IllegalArgumentException>(it) { SnapshotCodec.decode(it.encodeToByteArray()) }
        }
    }

    @Test
    fun `decode refuses a newer format before reading the rest`() {
        val newer = """{"format":${SNAPSHOT_FORMAT + 1},"anything":true}""".encodeToByteArray()
        assertEquals(
            SNAPSHOT_FORMAT + 1,
            assertFailsWith<NewerSnapshotFormatException> { SnapshotCodec.decode(newer) }.format,
        )
    }

    /** Calls [action] with a copy of [root] that lacks one key of one object, once for every key of every object. */
    private fun forEachKey(
        root: JsonElement,
        action: (JsonElement) -> Unit,
    ) {
        fun visit(
            element: JsonElement,
            rebuild: (JsonElement) -> JsonElement,
        ) {
            when (element) {
                is JsonObject -> {
                    element.keys.forEach { key -> action(rebuild(JsonObject(element - key))) }
                    element.forEach { (key, child) -> visit(child) { rebuild(JsonObject(element + (key to it))) } }
                }

                is JsonArray -> {
                    element.forEachIndexed { index, child ->
                        visit(child) { rebuild(JsonArray(element.toMutableList().also { list -> list[index] = it })) }
                    }
                }

                else -> {}
            }
        }
        visit(root) { it }
    }
}
