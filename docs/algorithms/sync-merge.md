# Sync merge

Two phones that practised apart must end up with everything either did. `SnapshotMerge` (in `:engine`,
`sync/SnapshotMerge.kt`) merges two `ProgressSnapshot`s (`:core:model`) and `SyncUseCase` runs one round of sync around
it. Both are pure domain code: the remote file is behind `SyncPort`, the phone's own data behind `SnapshotStorePort`.
The Drive adapter, sign-in and scheduling come later (#327).

## What a snapshot holds
Every learner (`ProfileData`: the profile, all attempts with their events and played notes, the reviews, the per-learner
settings), the pianos, the latency calibrations and the tombstones of deleted learners. Skill states are never carried:
they are derived from the reviews, so each phone rebuilds them after a merge. The per-phone settings (update check, last
piano) and which learner is active stay on the phone.

Each part that can change carries the time it last changed: a profile's `updatedAt` (its name), a setting's
`changedAt`, a piano's and a calibration's `updatedAt`. A setting that was never changed since the schema gained the
column counts as time 0, older than any change.

## The merge is order independent
`merge(a, b) == merge(b, a)` and `merge(m, m) == m` (for a merged `m`). So no rule may favour "local" or "remote". Every
clash is decided by a total order on the two values that ends in a comparison of their canonical JSON, the text the
snapshot codec writes for that item. Lists come out sorted by a stable key (ids, reviews by skill then day), so equal
snapshots give equal bytes.

1. **Profiles** by id. The tombstones are unioned, the later `deletedAt` kept per id. A profile whose merged `updatedAt`
   is not after its tombstone's `deletedAt` is dropped with all its data. Otherwise the newer `updatedAt` gives the
   profile (its name); a tie goes to the greater canonical JSON.
2. **Attempts** by id: union. The same id on both sides is not expected; the one with more played notes wins, then more
   events, then the greater canonical JSON.
3. **Reviews** by (skill, day) per learner: union. On a clash the review of the attempt that started later wins
   (looked up in the merged attempts; an attempt not found, such as a placement, counts as the earliest), then the
   greater attempt id, then the greater canonical JSON.
4. **Settings** by key per learner: the newer `changedAt` wins; a tie goes to the greater value.
5. **Pianos and calibrations** by device id: the newer `updatedAt` wins; a tie goes to the greater canonical JSON.
6. **Format.** A snapshot with a newer `format` than `SNAPSHOT_FORMAT` is not read or merged
   (`NewerSnapshotFormatException`). The codec reads the `format` field first, so a newer shape is refused before it is
   mis-decoded. There is no older format yet, so nothing is upgraded on read.

### Known limits
The merge is commutative and idempotent for any input. It is associative only when each review's attempt travels with
the review and no learner is revived across three snapshots:
- A review is judged by the start of its attempt, found in the merged attempts. A review whose attempt is only in a third
  snapshot is judged differently depending on the grouping. Reviews of attempts never leave their attempts behind in
  practice (both are written together), and placements, ear sets and quizzes have no attempt on either side.
- A tombstone drops a learner by comparing times. Phone A with the learner at time 1, phone B with a tombstone at 2 and
  phone C with the learner renamed at 3 merge to different results depending on the grouping (a rename after a delete
  revives the learner; the merge keeps whichever it saw last). Deletion is by random UUID and the tombstone is written at
  the moment of the delete, so this takes a rename of a learner on a phone that has not yet synced the delete.
The property tests (`SnapshotMergeTest`, fixed seeds) check associativity over generated snapshots built within these
limits, and the other two over unconstrained ones. A different rule for tombstones is an open question for later.

## One round of sync (`SyncUseCase.sync`)
1. Export this phone's snapshot (`SnapshotStorePort.export`).
2. Read the remote (`SyncPort.read`): none, or bytes and a version tag. Bad bytes (not JSON, a missing field, a value the
   model refuses) end the round with `Failed(OTHER)` and the remote is never overwritten; a newer format ends it with
   `Failed(NEWER_FORMAT)`. Neither side changes.
3. Merge, and write the merge with the version that was read (`SyncPort.write`). When the remote changed meanwhile the
   write answers false: read again, merge again and retry, at most `SYNC_MAX_CLASH_RETRIES` times (so at most that many
   plus one writes), then `Failed(CLASH)`.
4. Only after the remote write succeeded, replace this phone's data with the merge (`SnapshotStorePort.replace`), in one
   transaction together with each learner's skill states, rebuilt by replaying that learner's reviews
   (`ReviewReplay.statesOf`, the same rule `LearnerModel` applies to every review it records). The replace does not touch
   which learner is active.
5. A `SyncUnavailableException` of the remote (offline, signed out, remote full, server error) ends the round with the
   matching `Failed`; this phone is untouched. A failed replace after a good write leaves the remote ahead; the next
   round merges it in.

The wire shape of the snapshot is private to the codec (`SnapshotCodec`, private DTOs: ADR 0016 keeps the public model
plain Kotlin). It is UTF-8 JSON with every field written and instants as ISO-8601 text.
