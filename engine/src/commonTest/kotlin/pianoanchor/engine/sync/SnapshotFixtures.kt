package pianoanchor.engine.sync

import kotlinx.datetime.LocalDate
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.CalibrationEntry
import pianoanchor.core.model.ChordIncomplete
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.ProfileData
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Rating
import pianoanchor.core.model.Review
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.core.model.SettingEntry
import pianoanchor.core.model.StepCorrect
import pianoanchor.core.model.Tombstone
import kotlin.time.Instant

/** Builders for small snapshots; every instant is [at] of a second count. */
internal fun at(seconds: Long): Instant = Instant.fromEpochSeconds(seconds)

internal fun snapshot(
    vararg profiles: ProfileData,
    instruments: List<Instrument> = emptyList(),
    calibrations: List<CalibrationEntry> = emptyList(),
    tombstones: List<Tombstone> = emptyList(),
    format: Int = SNAPSHOT_FORMAT,
) = ProgressSnapshot(format, profiles.toList(), instruments, calibrations, tombstones)

internal fun profileData(
    id: String,
    name: String = "Learner $id",
    updatedAt: Long = 100,
    attempts: List<Attempt> = emptyList(),
    reviews: List<Review> = emptyList(),
    settings: List<SettingEntry> = emptyList(),
) = ProfileData(LearnerProfile(id, name, at(10), at(updatedAt)), attempts, reviews, settings)

/** A full run of [id] with [notes] played notes and an extra step event per [extraEvents]. */
internal fun attempt(
    id: String,
    startedAt: Long = 1_000,
    notes: Int = 1,
    extraEvents: Int = 0,
    missing: Set<MidiNote> = emptySet(),
) = Attempt(
    id = id,
    passageId = "twinkle",
    deviceId = "usb-1",
    startedAt = at(startedAt),
    durationNanos = 1_000_000_000,
    stepCount = 2,
    wrongNotes = 0,
    incompleteChords = missing.size.coerceAtMost(1),
    accuracy = 1.0,
    band = Band.CLEAN,
    events =
        buildList {
            add(StepCorrect(0, 0))
            repeat(extraEvents) { add(StepCorrect(it + 1L, 0)) }
            if (missing.isNotEmpty()) add(ChordIncomplete(100, 1, missing))
            add(PassageComplete(1_000, 1))
        },
    tempoBpm = 80,
    playedNotes = List(notes) { PlayedNote(MidiNote(60 + it), 70, it * 10L, it * 10L + 5, it * 10L + 5) },
)

internal fun review(
    skill: String,
    attemptId: String,
    day: Int = 1,
    rating: Rating = Rating.GOOD,
) = Review(skill, LocalDate(2026, 11, day), rating, attemptId, unaided = true)

internal fun setting(
    key: String,
    value: String,
    changedAt: Long,
) = SettingEntry(key, value, at(changedAt))

internal fun piano(
    deviceId: String,
    name: String = "Piano",
    updatedAt: Long = 100,
) = Instrument(deviceId, name, null, at(10), at(20), at(updatedAt))

internal fun calibration(
    deviceId: String,
    offsetNanos: Long,
    updatedAt: Long,
) = CalibrationEntry(deviceId, offsetNanos, at(updatedAt))

internal fun ProgressSnapshot.bytes(): String = SnapshotCodec.encode(this).decodeToString()
