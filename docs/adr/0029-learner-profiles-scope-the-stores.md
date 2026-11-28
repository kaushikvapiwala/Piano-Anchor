# 0029. Learner profiles scope the stores

- Status: accepted
- Date: 2026-11-28

## Context
Several learners (a parent and a child) share one phone and need their own plan, streak and history (#325). Pianos and
latency calibration belong to the phone. Sync (M8.2, M8.3) comes later and will carry every profile.

## Decision
1. `LearnerProfile(id, name, createdAt)` and `ProfileRepositoryPort` are new; the other repository ports stay
   profile-agnostic. The adapters are scoped instead, so no screen or ViewModel takes a profile.
2. Scoping is done in SQL. `profile.active` marks the one active row (a partial unique index allows at most one) and
   every learner-owned query filters by `profile_id = (SELECT id FROM profile WHERE active = 1)`; inserts take the same
   value. The id is read on every call, never cached, and a query that names `profile` re-runs its flow when the active
   profile changes. Constructors of the existing adapters do not change.
3. `attempt`, `review`, `skill_state` and `setting` gain `profile_id`; `attempt_event` and `attempt_note` belong
   through their attempt. `review`, `skill_state` and `setting` have it in their primary key (two learners review the
   same skill on the same day). No foreign keys: deleting a profile removes its rows by hand in one transaction, which
   `attempt_note` needed anyway.
4. Settings stay one port with two key spaces. The per-phone fields (`updateCheckOn`, `lastUpdateCheck`,
   `latestRelease`, `dismissedUpdate`, `lastPiano`) are stored under the empty profile id, everything else under the
   active profile. A separate `DeviceSettings` type and port would have changed every reader of `Settings` for no
   behaviour gain.
5. Schema 12 to 13 gives an existing install one active profile, id `me` and name "Me" (`DEFAULT_PROFILE_NAME`, the
   migration default), created at the epoch so it sorts first, owning every existing row. A fresh install has none
   until the onboarding's name step creates the first learner (part 2; no learner is created at start-up).
   Schema 13 to 14 adds `profile.last_active_ms` (the picker's "last active first" order, exposed as
   `ProfileRepositoryPort.byLastActive`): set when a learner is created or made active, and always one above the
   highest stamp, so equal or backwards clock readings still order the learners.
6. Deleting the active profile makes the oldest remaining one active; deleting the last profile is refused.

## Consequences
A learner write with no profile fails with `StorageUnavailableException` (the column is NOT NULL), so the composition
root creates the first profile before any screen reads. The existing attempt indexes do not include the profile; the
profile filter runs on the rows they find, which is cheap for a few learners. Sync will have to carry the profile id.
