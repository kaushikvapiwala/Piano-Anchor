@file:Suppress("TooManyFunctions") // One mapper per type of the snapshot, in each direction.

package pianoanchor.engine.sync

import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.CalibrationEntry
import pianoanchor.core.model.ChordIncomplete
import pianoanchor.core.model.HintLevel
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.InstrumentIdentity
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.MatchEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.ProfileData
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Rating
import pianoanchor.core.model.Review
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.SettingEntry
import pianoanchor.core.model.StepCorrect
import pianoanchor.core.model.Tombstone
import pianoanchor.core.model.WrongNote
import kotlin.time.Instant

// The wire shape of a snapshot (ADR 0016: the public model stays plain Kotlin, private DTOs carry the JSON). Every
// field is written, none has a default, so a field added later changes the format version. Instants are ISO-8601 text,
// days ISO dates, enums their names. Sets are written as sorted lists, so equal values give equal text.

@Serializable
internal class SnapshotDto(
    val format: Int,
    val profiles: List<ProfileDataDto>,
    val instruments: List<InstrumentDto>,
    val calibrations: List<CalibrationDto>,
    val tombstones: List<TombstoneDto>,
)

@Serializable
internal class ProfileDataDto(
    val profile: LearnerDto,
    val attempts: List<AttemptDto>,
    val reviews: List<ReviewDto>,
    val settings: List<SettingDto>,
)

@Serializable
internal class LearnerDto(
    val id: String,
    val name: String,
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
internal class AttemptDto(
    val id: String,
    val passageId: String,
    val deviceId: String,
    val startedAt: String,
    val durationNanos: Long,
    val stepCount: Int,
    val wrongNotes: Int,
    val incompleteChords: Int,
    val accuracy: Double,
    val band: String,
    val events: List<EventDto>,
    val tempoBpm: Int?,
    val playedNotes: List<PlayedNoteDto>,
    val latencyOffsetNanos: Long?,
    val hintLevel: String,
    val hintShown: Boolean,
    val mode: String,
    val spot: BarRangeDto?,
    // The snapshot format is unchanged: the app has not launched, so no snapshot without this field exists.
    val pedalPresses: Int,
)

@Serializable
internal sealed interface EventDto

@Serializable
@SerialName("step_correct")
internal class StepCorrectDto(
    val t: Long,
    val step: Int,
) : EventDto

@Serializable
@SerialName("wrong_note")
internal class WrongNoteDto(
    val t: Long,
    val step: Int,
    val note: Int,
) : EventDto

@Serializable
@SerialName("chord_incomplete")
internal class ChordIncompleteDto(
    val t: Long,
    val step: Int,
    val missing: List<Int>,
) : EventDto

@Serializable
@SerialName("passage_complete")
internal class PassageCompleteDto(
    val t: Long,
    val step: Int,
) : EventDto

@Serializable
internal class PlayedNoteDto(
    val pitch: Int,
    val velocity: Int,
    val down: Long,
    val up: Long,
    val soundingEnd: Long,
)

@Serializable
internal class BarRangeDto(
    val first: Int,
    val last: Int,
)

@Serializable
internal class ReviewDto(
    val skillId: String,
    val day: String,
    val rating: String,
    val attemptId: String,
    val unaided: Boolean,
)

@Serializable
internal class SettingDto(
    val key: String,
    val value: String,
    val changedAt: String,
)

@Serializable
internal class InstrumentDto(
    val deviceId: String,
    val name: String,
    val identity: IdentityDto?,
    val firstSeen: String,
    val lastSeen: String,
    val updatedAt: String,
    // The snapshot format is unchanged: the app has not launched, so no snapshot without this field exists.
    val sustainPedal: Boolean,
)

@Serializable
internal class IdentityDto(
    val manufacturerId: List<Int>,
    val family: Int,
    val model: Int,
    val version: List<Int>,
)

@Serializable
internal class CalibrationDto(
    val deviceId: String,
    val offsetNanos: Long,
    val updatedAt: String,
)

@Serializable
internal class TombstoneDto(
    val profileId: String,
    val deletedAt: String,
)

internal fun ProgressSnapshot.toDto() =
    SnapshotDto(
        format,
        profiles.map { it.toDto() },
        instruments.map { it.toDto() },
        calibrations.map { it.toDto() },
        tombstones.map { it.toDto() },
    )

/** The model of this DTO; every value is checked by the model's own rules (an [IllegalArgumentException] if broken). */
internal fun SnapshotDto.toModel() =
    ProgressSnapshot(
        format,
        profiles.map { it.toModel() },
        instruments.map { it.toModel() },
        calibrations.map { CalibrationEntry(it.deviceId, it.offsetNanos, Instant.parse(it.updatedAt)) },
        tombstones.map { Tombstone(it.profileId, Instant.parse(it.deletedAt)) },
    )

internal fun ProfileData.toDto() =
    ProfileDataDto(
        profile.toDto(),
        attempts.map { it.toDto() },
        reviews.map { it.toDto() },
        settings.map { it.toDto() },
    )

private fun ProfileDataDto.toModel() =
    ProfileData(
        profile.toModel(),
        attempts.map { it.toModel() },
        reviews.map {
            Review(
                it.skillId,
                LocalDate.parse(it.day),
                Rating.valueOf(it.rating),
                it.attemptId,
                it.unaided,
            )
        },
        settings.map { SettingEntry(it.key, it.value, Instant.parse(it.changedAt)) },
    )

internal fun LearnerProfile.toDto() = LearnerDto(id, name, createdAt.toString(), updatedAt.toString())

private fun LearnerDto.toModel() = LearnerProfile(id, name, Instant.parse(createdAt), Instant.parse(updatedAt))

internal fun Attempt.toDto() =
    AttemptDto(
        id,
        passageId,
        deviceId,
        startedAt.toString(),
        durationNanos,
        stepCount,
        wrongNotes,
        incompleteChords,
        accuracy,
        band.name,
        events.map { it.toDto() },
        tempoBpm,
        playedNotes.map { PlayedNoteDto(it.pitch.number, it.velocity, it.downNanos, it.upNanos, it.soundingEndNanos) },
        latencyOffsetNanos,
        hintLevel.name,
        hintShown,
        mode.name,
        spot?.let { BarRangeDto(it.first, it.last) },
        pedalPresses,
    )

private fun AttemptDto.toModel() =
    Attempt(
        id = id,
        passageId = passageId,
        deviceId = deviceId,
        startedAt = Instant.parse(startedAt),
        durationNanos = durationNanos,
        stepCount = stepCount,
        wrongNotes = wrongNotes,
        incompleteChords = incompleteChords,
        accuracy = accuracy,
        band = Band.valueOf(band),
        events = events.map { it.toModel() },
        tempoBpm = tempoBpm,
        playedNotes =
            playedNotes.map { PlayedNote(MidiNote(it.pitch), it.velocity, it.down, it.up, it.soundingEnd) },
        latencyOffsetNanos = latencyOffsetNanos,
        hintLevel = HintLevel.valueOf(hintLevel),
        hintShown = hintShown,
        mode = RunMode.valueOf(mode),
        spot = spot?.let { BarRange(it.first, it.last) },
        pedalPresses = pedalPresses,
    )

private fun MatchEvent.toDto(): EventDto =
    when (this) {
        is StepCorrect -> StepCorrectDto(timestampNanos, stepIndex)
        is WrongNote -> WrongNoteDto(timestampNanos, stepIndex, note.number)
        is ChordIncomplete -> ChordIncompleteDto(timestampNanos, stepIndex, missing.map { it.number }.sorted())
        is PassageComplete -> PassageCompleteDto(timestampNanos, stepIndex)
    }

private fun EventDto.toModel(): MatchEvent =
    when (this) {
        is StepCorrectDto -> StepCorrect(t, step)
        is WrongNoteDto -> WrongNote(t, step, MidiNote(note))
        is ChordIncompleteDto -> ChordIncomplete(t, step, missing.mapTo(LinkedHashSet(), ::MidiNote))
        is PassageCompleteDto -> PassageComplete(t, step)
    }

internal fun Instrument.toDto() =
    InstrumentDto(
        deviceId,
        name,
        identity?.let { IdentityDto(it.manufacturerId, it.family, it.model, it.version) },
        firstSeen.toString(),
        lastSeen.toString(),
        updatedAt.toString(),
        sustainPedal,
    )

private fun InstrumentDto.toModel() =
    Instrument(
        deviceId,
        name,
        identity?.let { InstrumentIdentity(it.manufacturerId, it.family, it.model, it.version) },
        Instant.parse(firstSeen),
        Instant.parse(lastSeen),
        Instant.parse(updatedAt),
        sustainPedal,
    )

internal fun CalibrationEntry.toDto() = CalibrationDto(deviceId, offsetNanos, updatedAt.toString())

internal fun Review.toDto() = ReviewDto(skillId, day.toString(), rating.name, attemptId, unaided)

internal fun SettingEntry.toDto() = SettingDto(key, value, changedAt.toString())

internal fun Tombstone.toDto() = TombstoneDto(profileId, deletedAt.toString())
