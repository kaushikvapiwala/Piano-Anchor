# 0030. Google Drive sync through Play services

- Status: accepted
- Date: 2026-11-28

## Context
M8 lets one learner's progress follow them to another phone or a reinstall (ADR 0009). The owner chose Google Drive's
hidden app-data folder: the app sees only its own file and the learner can't browse it. Signing in on Android without
a browser tab and a redirect setup means Google Play services. Its client library (`play-services-auth`) is under
Google's Android SDK licence, not an open-source one, which the Apache-2.0-only rule (AGENTS.md) forbids.

## Decision
1. **One licence exception.** `com.google.android.gms:play-services-auth` and the Play services artifacts it pulls in
   (`play-services-auth-api-phone`, `-auth-base`, `-base`, `-basement`, `-fido`, `-tasks`) are allowed in
   `platform/android-network` only, and only for sign-in and authorisation (`PlayServicesAccountAdapter`). An
   architecture test fails on a `com.google.android.gms` import anywhere else. The app works fully without it: with no
   Play services, or no sign-in, nothing changes. `.github/workflows/security.yml` names exactly these purls in
   `allow-dependencies-licenses`; `allow-licenses` is not widened.
2. **Drive calls are our own.** Five REST v3 requests over the module's HTTP seam (`docs/protocols/drive-sync.md`);
   the Google Drive Java client (heavy, old HTTP stack) is not used.
3. **What is sent where.** Only the progress snapshot (`ProgressSnapshot`: every learner's runs, reviews, settings,
   the pianos and calibrations, the tombstones) goes to the account's own hidden Drive folder, over HTTPS, each request
   carrying only the bearer token. Google also learns the account's email at sign-in and the app's package and key
   (the OAuth client). No analytics, no other server. Play services is never called before the learner taps "Sign in
   with Google": the signed-in email is kept locally, and `AccountPort.available` looks for the Play services package
   without calling it.
4. **Sign-in works on the release key and one fixed debug key** (a CI secret, `docs/RELEASING.md`); other builds show
   "Sign-in isn't available" (`BuildConfig.SIGN_IN_KEY_REGISTERED`).
5. **WorkManager** (AndroidX, Apache-2.0) runs the triggers as one unique work with a `CONNECTED` network constraint
   and exponential backoff from `Tunables.SYNC_BACKOFF_MINUTES`. It gives network constraints, backoff and survival
   across process death, which would be real code to build.
6. Automatic sync only: on app start, after a session and when the network returns. No "Sync now", no "Last synced".

## Consequences
- The release APK carries Play services' client classes (about a megabyte after R8) and the release needs the owner's
  Google Cloud project (`docs/RELEASING.md`).
- Google's "Testing" publishing status caps users at the owner's test users; whether `drive.appdata` needs
  verification before inviting others is for the owner to check.
- Another cloud provider would be another adapter behind `SyncPort` and `AccountPort`; the engine doesn't change.
