package pianoanchor.engine.sync

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.SNAPSHOT_FORMAT

/** Thrown for a snapshot of a newer app: its [format] is above [SNAPSHOT_FORMAT], so it is not read or merged. */
public class NewerSnapshotFormatException(
    public val format: Int,
) : Exception("snapshot format $format is newer than the $SNAPSHOT_FORMAT this app knows")

private const val FORMAT_KEY = "format"

/** The one JSON of the snapshot: every default written, so a field added later never changes old bytes. */
internal val snapshotJson: Json = Json { encodeDefaults = true }

/**
 * Reads and writes a [ProgressSnapshot] as the remote file's bytes (UTF-8 JSON, `docs/algorithms/sync-merge.md`).
 * The wire shape is private (`SnapshotDto`); sets are written in note order, so equal snapshots give equal bytes.
 */
public object SnapshotCodec {
    /** The bytes of [snapshot]. */
    public fun encode(snapshot: ProgressSnapshot): ByteArray = canonicalJson(snapshot.toDto()).encodeToByteArray()

    /**
     * The snapshot in [bytes], upgraded to [SNAPSHOT_FORMAT] (there is no older format yet, so none to upgrade).
     * @throws NewerSnapshotFormatException when it was written by a newer app.
     * @throws IllegalArgumentException when [bytes] are not a snapshot: not JSON, a field missing or a value that the
     * model refuses.
     */
    public fun decode(bytes: ByteArray): ProgressSnapshot {
        val text = bytes.decodeToString()
        val format = formatOf(text)
        if (format > SNAPSHOT_FORMAT) throw NewerSnapshotFormatException(format)
        return snapshotJson.decodeFromString<SnapshotDto>(text).toModel()
    }

    /** The `format` of the snapshot text, read before the rest so a newer shape is refused, not misread. */
    private fun formatOf(text: String): Int {
        val format = snapshotJson.parseToJsonElement(text).jsonObject[FORMAT_KEY]
        return requireNotNull(format) { "not a snapshot: no format" }.jsonPrimitive.int
    }
}

/** The JSON of [dto], the string two values are compared by when nothing else tells them apart. */
internal inline fun <reified T> canonicalJson(dto: T): String = snapshotJson.encodeToString(dto)
