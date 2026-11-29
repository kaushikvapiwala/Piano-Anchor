# Google Drive sync

How `:platform:android-network` keeps the progress snapshot (`docs/algorithms/sync-merge.md`) in the learner's Google
Drive, behind `SyncPort`, and signs in behind `AccountPort` (M8.3, ADR 0030). Code:
`platform/android-network/src/commonMain/kotlin/pianoanchor/platform/androidnetwork/DriveSyncAdapter.kt` (requests),
`platform/android-network/src/commonMain/kotlin/pianoanchor/platform/androidnetwork/PlayServicesAccountAdapter.kt`
(account rules) and the glue in `platform/android-network/src/androidMain/kotlin/pianoanchor/platform/androidnetwork/`.

## Sign-in
- Only after the learner taps "Sign in with Google". Play services' authorization API asks for the scopes
  `https://www.googleapis.com/auth/drive.appdata` and `email`; the consent screen runs from the foreground activity.
- The account's email is kept in private preferences, so the app knows it is signed in at start without calling Play
  services. Each sync asks Play services for a token for that account without any screen; if Google needs the learner
  again (revoked, expired) that is `SIGNED_OUT` and Settings shows "Sync paused: Sign in again".
- "Sign out" forgets the email and asks Google to revoke the grant (best effort). Nothing is deleted from the phone or
  Drive.
- Available only when Play services is installed and the build is signed with a registered key (release, or the fixed
  debug key, `docs/RELEASING.md`).

## The file
One file `piano-anchor-progress.json` in the hidden `appDataFolder`, holding the whole `ProgressSnapshot` as JSON,
written whole. The version tag is Drive's own `version` of the file. A second copy (two phones creating at once) is
ignored: reads and updates use the oldest, "delete" removes all of them, and the next merge heals the rest.

## Requests (all HTTPS, header `Authorization: Bearer <token>`, `Content-Type` only on uploads)
| Port call | Requests |
|---|---|
| `read` | `GET /drive/v3/files?spaces=appDataFolder&q=name = 'piano-anchor-progress.json' and trashed = false&orderBy=createdTime&fields=files(id,version)`, then `GET /drive/v3/files/<id>?alt=media`. The version is read before the content, so content newer than its tag only makes the next write clash and retry. |
| `write`, no file yet | the same lookup, then `POST /upload/drive/v3/files?uploadType=multipart` with metadata (name, parent `appDataFolder`) and the bytes |
| `write`, file exists | the same lookup, a comparison of its `version` with the expected one (false when it moved), then `PATCH /upload/drive/v3/files/<id>?uploadType=media`. A PATCH leaves `HttpURLConnection` as a POST with `X-HTTP-Method-Override: PATCH`, which Google's APIs accept. |
| `delete` | the lookup, then `DELETE /drive/v3/files/<id>` for each match (404 counts as gone) |

Drive has no conditional update, so the window between the version check and the PATCH is not closed. It is small, and
the merge is idempotent and commutative: a write that overwrote another phone's newer one loses nothing for good,
because that phone still holds its data and its next sync merges it back in.

## Errors
Every failure is a `SyncUnavailableException` with a `SyncFailure` reason:
| Answer | Reason | Learner sees |
|---|---|---|
| 401, or 403 `insufficientPermissions`/`authError`/`forbidden`, no token | `SIGNED_OUT` | "Sync paused: Sign in again" |
| 403 `storageQuotaExceeded` | `REMOTE_FULL` | "Sync paused: Your Google Drive is full" |
| IO failure, 5xx, 429, 404 (file went), 403 rate limits | `OFFLINE` | nothing; WorkManager retries with backoff |
| other 4xx, an unreadable answer | `OTHER` | nothing; retried |
A newer snapshot format (`NEWER_FORMAT`) is found by the engine, not here: "Sync paused: Update the app to sync".

## Privacy
Only the snapshot is uploaded; the requests carry only the bearer token (plus the transport's own headers). No
analytics. The log (`PianoAnchorNet`) records method, path and status, never a token or a body.
