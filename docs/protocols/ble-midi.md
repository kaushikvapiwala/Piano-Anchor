# Bluetooth LE MIDI

How `:platform:android-midi` finds, connects and keeps Bluetooth LE MIDI pianos (slice 1.4b), behind
`MidiDiscoveryPort`. Code: `AndroidMidiAdapter.kt`, `BluetoothConnections.kt` and `ReconnectPolicy.kt` (logic, `commonMain`) and
`MidiManagerSystem.kt` (glue, `androidMain`). Listing, opening and timestamps work as for any device; see
`docs/protocols/android-midi.md`.

## Background
- BLE MIDI devices advertise the service UUID `03B80E5A-EDE8-4B33-A751-6CE34EC4C700`. The scan filters on it only.
- MIDI has to be connected from an app: Android's settings do not open a MIDI link. Settings pairing can still bond
  the piano's MIDI side (a piano can show up there as "… Audio" next to a separate BLE device "… MIDI"); when it does,
  Android caches the service list of the bond, and `known()` offers such a piano (see "Known pianos"). The owner device
  check in `docs/ROADMAP.md` verifies this on the real piano.
- `MidiManager.openBluetoothDevice` hands the link to Android's own BLE MIDI service, which asks for a high
  connection priority and a large MTU by itself. It never reconnects: when the link drops it closes the device and
  removes it from the device list, and the app has to open it again.
- Most pianos accept one BLE central at a time. While another app or computer is connected, the piano does not
  advertise and a scan does not find it.
- On API 31+ (our minSdk) scanning needs `BLUETOOTH_SCAN`, declared with `neverForLocation`, and connecting needs
  `BLUETOOTH_CONNECT`. The library manifest declares both; asking the user for them is the app's job (slice 1.4m).

## Scan
- `scan()` emits an empty list first, then the list of devices found so far after each new one, de-duplicated by
  address, and completes after `Tunables.BLE_SCAN_TIMEOUT_MS` (12 s) or when the collector cancels. Scan mode is
  low latency.
- A found device gets the id `ble:<ADDRESS>` (upper case), the same id it is listed under once connected, and the
  name from its advertisement, else the placeholder "MIDI device".
- Devices already listed when the scan starts (connected) are left out.

## Connect, drop, reconnect
- `connect(device)` takes a device found by a scan of the same adapter, or one whose id is `ble:<ADDRESS>`: the
  adapter reads the address from the id and opens it without a scan, as when the app reconnects the stored last
  piano at start (any other unknown id, such as `usb:`, fails with `MidiDeviceUnavailableException`; so does an
  address that does not answer). It opens the device through Android's BLE MIDI service and returns once the input and
  output listings show it. If it is not listed within `BLE_LISTED_TIMEOUT_MS` (5 s) of opening (the link dropped
  in between), the handle is closed and `connect` fails; during reconnecting such an open counts as a failed
  attempt. A device that is already connected and listed is left as it is; one that is waiting to
  be reopened is opened again at once.
- When the link drops, the adapter rides it out (next section). The adapter closes the dead handle and reopens the device after `BLE_RECONNECT_INITIAL_MS` (1 s),
  doubling the wait up to `BLE_RECONNECT_MAX_MS` (30 s). No attempt starts later than `BLE_RECONNECT_GIVE_UP_MS`
  (5 min, counted over the waits) after the drop; then the adapter forgets the device and lets go of its senders.
  While Bluetooth is off or a permission is missing no attempt is made and nothing counts: the adapter only polls
  every `BLE_RECONNECT_INITIAL_MS`, so a Bluetooth that comes back later still finds the piano reopened. After a successful reopen the device is
  listed under the same id; callers collect `events()` again. A later drop starts the backoff over.
- `disconnect(device)` stops the retries and closes every input and output the adapter holds for the device (see
  "The output link leak"), then the Bluetooth handle. Connected devices are remembered in memory only; the last
  piano across restarts is `Settings.lastPiano`.
- `connect` waits for Android's open for at most `BLE_OPEN_TIMEOUT_MS` (10 s) and then fails with
  `MidiDeviceUnavailableException`; the keeper's reopen is bounded the same way. The adapter's lock guards only the
  bookkeeping, never that wait: connects to the same device queue on a lock of their own, and `disconnect` never
  waits for a hung open. An open that answers after a `disconnect` is closed at once; one that answers after the
  timeout closes its device through the usual cancellation path.
- Reconnecting runs in the scope the adapter was created with (an app-lived scope on Android; see ADR 0015).
- Errors: a missing permission gives `BluetoothUnavailableException(PERMISSION_DENIED)`; Bluetooth off or no
  Bluetooth LE scanning (`SCAN_FAILED_FEATURE_UNSUPPORTED`) gives `BLUETOOTH_OFF`; any other scan failure code gives
  `SCAN_FAILED` ("Couldn't search right now. Try again in a few seconds.").

## The output link leak
Android keeps a Bluetooth MIDI device's GATT link up while any client holds the device open. The adapter opens an
output sender per device for the Identity Request and the link-delay measurement and used to close it only when a
later `send()` noticed the device was gone. After "Forget" (or the onboarding's release of pianos not chosen) the app
therefore still held the piano: it stayed connected to the phone, stopped advertising, and the next scan found
nothing until the piano was restarted. Now each sender is recorded with its device id, and `disconnect(device)`, or a
keeper that gives up, closes them. It also closes the input port of every open `events()` flow of that device and
ends the flow, exactly as a drop past `BLE_DROP_GRACE_MS` does, so the screens show their usual disconnected or
reconnecting state; a reader that should carry on (Today's pedal, the monitor's session) opens the piano again when
it is listed again after the app returns to the foreground. Without this the readers kept the GATT link up.

## Known pianos
`known()` lists the pianos Android already knows and `connect` can open without a scan: devices bonded to the phone
of type LE or dual whose cached service list contains the BLE MIDI service (names from the bond), plus
`Settings.lastPiano` when it is Bluetooth, minus anything listed. A bonded piano that is already GATT-connected, or
that only lists the service UUID in its scan response, never shows up in a scan; this is how it is found. It needs
`BLUETOOTH_CONNECT`; without it, or with Bluetooth off, the list is empty. It never throws.

## Other paired devices
Some phones bond a BLE piano without caching its MIDI service, so `known()` never lists it. `otherPaired()` offers
those bonded devices for an explicit "Try as piano": type LE or dual-mode, and the cached service list is null or
empty. Devices with the BLE MIDI service are `known()` instead. Classic-only peers (headphones, speakers and other
Bluetooth Audio) are never offered, since they cannot be pianos. Listed devices, `known()` devices and
`Settings.lastPiano` are left out; a forgotten piano stays in, because the learner may try it again. It needs
`BLUETOOTH_CONNECT`; without it, or with Bluetooth off, the list is empty. It never throws.

Nothing here is auto-connected. `connect` takes the normal open path, which is the validation: a device that opens
and is listed with MIDI ports works; one that does not open, or exposes no MIDI ports, throws
`MidiDeviceUnavailableException` within `BLE_OPEN_TIMEOUT_MS`.

## Auto-connect and the background
`PianoAutoConnect` (engine) is started by `MainActivity.onStart` and
stopped by `onStop`, through one helper that Today, the session, Songs, Pianos and the lifecycle hook share.
- **Selection and Ready.** Whenever the listed inputs or `Settings.lastPiano` change, the helper picks the **selected
  piano** (`Ready`): if `lastPiano` is listed (by id), it is `Ready`; if nothing is remembered and one input is listed,
  that input is `Ready` without writing to settings; if two or more inputs are listed with none remembered, the state
  is `Ambiguous` (no connect runs); if `lastPiano` is gone and is not Bluetooth, the state is `Unavailable` (offering the
  first listed input as an alternative, if any; nothing is connected); if `lastPiano` is gone and is Bluetooth, rounds
  try only `lastPiano` (never `known()`), reporting `Unavailable` instead of `Idle`/`Connecting`/`Failing` while
  another input is listed; if nothing is remembered and nothing is listed, rounds try `known()`. A connect that
  finishes after the selection changed never sets `Ready` or overwrites `lastPiano`. Calling `use(device)` remembers a
  listed input as `lastPiano` without connecting anything.
- **Confirmation by first note.** A piano the learner picks on Pianos that is not remembered is not remembered at once:
  Pianos selects it, so its own note-log session is the only reader, and the first Note On from that session calls
  `use(device)`. Pedal, clock and other messages don't count and nothing is read from other inputs. After
  `FIRST_NOTE_CHECK_MS` (20 s) with no Note On nothing is remembered. Leaving Pianos ends the check, and the input is
  released first as for any handoff. A remembered piano that comes back is never re-checked.
- **Every screen reads the selected piano.** Today, the session, Songs and the screens they open (Practice, Lesson,
  Quiz, Ear, Calibration) practise on the `Ready` device; with none `Ready`, a start goes to Pianos. Pianos keeps its
  own selected device, the one being inspected.
- **Forget.** The phone stores forgotten device ids and skips them on automatic connection. A forgotten listed piano
  is eligible only if already selected. The Android bond remains paired. An explicit connection clears the exclusion, and selection is saved after the first-note check.
- **Rounds.** Before connecting, the helper probes `scan()`, which fails at once when Bluetooth can't be used without
  starting a radio scan: a missing permission ends in `NeedsPermission` (the chip reads "Allow Bluetooth"; granting the
  permission calls `start` again), `BLUETOOTH_OFF` enters `BluetoothOff` and waits without counting an attempt, and a
  scan the platform refuses (`SCAN_FAILED`) stays `Idle` (or `Unavailable` when an alternative is listed) and waits.
  Otherwise it tries each candidate, each `connect` bounded by `BLE_OPEN_TIMEOUT_MS`. After a round fails it waits
  `AUTO_CONNECT_RETRY_INITIAL_MS` (3 s), doubling up to `AUTO_CONNECT_RETRY_MAX_MS` (30 s), and tries again for as long
  as it is started. A success when nothing was remembered stores `lastPiano`. When the Ready piano leaves the list, the
  helper re-evaluates selection and starts backoff over at once, even if other inputs stay listed.
- **Failing.** After `AUTO_CONNECT_HINT_ATTEMPTS` (3) failed opens of one piano the state is `Failing`: Pianos says
  "Can't reach <name>. Is it switched on? If it was paired with another phone or reset, remove it in Bluetooth settings, then turn the
  piano off and on." with a button to Android's Bluetooth settings, and Today's chip reads "Can't reach <name>". The
  attempts go on.
- **Background.** When the app goes to the background (`onStop`) it waits `BACKGROUND_RELEASE_GRACE_MS` (30 s); coming
  back sooner changes nothing (a glance at Recents or the notification shade keeps the piano). Only after the grace
  period the helper stops and disconnects every Bluetooth piano it tried and every Bluetooth piano that is listed
  (Pianos and the onboarding connect through the same port), so the phone, its settings and other apps can reach the
  piano. While a system screen the app opened itself is showing (the Bluetooth permission dialogs, the file pickers
  for Export fixture and Save Kit, Google's sign-in consent) no timer runs; it starts when the last one returns and
  the app is still away (coming back to the app ends that hold, even if a screen never returned). Jumps to Android
  settings do not count. USB pianos are untouched. A practice run in progress
  is a drop like any other (see "Resume after a drop"). Coming back starts the loop again. Forget stops the loop first, so it
  does not take the piano back as soon as it is let go.

## Riding out a brief drop
Android's link to some pianos drops for 1 to 3 s and comes back by itself, so the adapter hides short drops from
its readers. It applies only to Bluetooth devices the adapter keeps connected (`connect` was called and
`disconnect` was not); a USB device that leaves is gone at once, as is a Bluetooth device the user disconnected.
- **Listing.** When a kept device leaves the system list, `inputDevices` goes on listing it for up to
  `BLE_DROP_GRACE_MS` (5 s). If the system lists it again within that time (under the same id, with a new system
  id) the listing never changes (the hold is shared, so a reader that starts during the gap sees the device too); if not, the device is removed when the grace ends. `disconnect`, or the
  reconnecting giving up, removes it at once.
- **Events.** When a kept device's input closes, `events()` stays open and waits for the system to list the device
  again, up to `BLE_DROP_GRACE_MS` counted from the moment the system list drops it (the same moment the list's hold
  starts, so a flow never ends while its device is still listed). It first emits `LinkDropped` (stamped like `LinkResumed`) so readers know nothing arrives; a device that is not kept ends the flow with none. It ends at once if the device stops being kept
  (`disconnect`, or the reconnecting gave up). The parser starts afresh on the new link. It then opens the new input, emits `LinkResumed` and carries on with the
  messages that follow. `LinkResumed` is stamped with the clock the platform stamps use, never earlier than the
  last event, so stamps keep to the port's non-decreasing rule. If the device is not back in time, or its input can't
  be opened, the flow completes as before. Cancelling the collector during the wait closes nothing a second time:
  the old input was closed before the wait began.
- **What readers do.** Messages sent in the gap are lost. The onboarding, Pianos, Today and Songs see nothing (the
  list and the note stream carry on); the monitor shows no line; a wait-mode run carries on, as it only waits for
  the next right note (keys and held notes are released at the resume); a timed run, whose take would be missing notes, is discarded unsaved and starts over like
  Restart, saying "The piano disconnected for a moment. Starting again." until the next note. A spot loop restarts
  its current loop and keeps its clean streak.
- **Pedal hints.** "Tap the pedal to ..." hides at `LinkDropped` and returns at the `InputOpened` that follows the
  resume, since a tap in the gap can't be heard (every pedal reader calls `pedalListening`).
- Assumption: a reopened device keeps its id, because ids come from the Bluetooth address.

## Resume after a drop
A drop the adapter does not ride out (the flow completes or fails with `MidiDeviceUnavailableException`), and the
background release above, end a practice run's reader. The practice screen (`PracticeViewModel`) then keeps its place
in memory (passage, mode, rung, spot loop, guided-repair counters; no new storage):
- It discards the partial take (nothing saved, no learner record, no Results) and shows "Reconnecting to <name>…".
  No reader is open while it waits.
- It waits for `PianoAutoConnect.state` to show the same piano (by id) Ready. That Ready may be stale (the drop is not
  on the list yet) or the reopen may fail, so it waits `RESUME_RETRY_MS` (1 s) with the Ready still holding and then
  checks that a reader really opens (a probe reader, closed again at once). Until then the screen shows "Reconnecting…"
  (the status line at once, the dialog after `RECONNECT_DIALOG_DELAY_MS`, 2 s),
  and a failing reopen just waits and tries again. A different piano becoming Ready does not resume the screen.
  Waiting never times out; after `RESUME_HELP_AFTER_MS` (15 s) from the drop the dialog also offers "Open Pianos", which
  sits on top of the screen so back returns to the same checkpoint.
- Once the piano opens it prepares the same rung: a timed rung opens one new reader and waits for the pedal or Start
  and then counts in afresh, a Wait rung that had matched notes carries on at the step it was waiting for (same run, matched notes kept, hints restarted from that step; the time the piano was away is cut out of the take, so it counts as no pause and no held note, and a chord half played at the drop is played again; before the first note it starts afresh), a dropped listen-and-tap take returns to the Tap cue
  (no reader until the learner taps). A pedal that was held when the link dropped needs a release first. The foreground
  return after the background release comes back the same way.
- "Reconnect now" (Bluetooth pianos only; the dialog's button) calls `PianoAutoConnect.connectChosen` once for the
  dropped piano. A failure changes nothing visible; the automatic wait goes on. It ends when the piano is back.
- A screen that opened with no Ready piano keeps the old "Piano disconnected" card.
- The lesson and the review quiz recover the same way (`LessonViewModel`, `QuizViewModel`, one shared wait,
  `PianoRecovery`): the same status line, dialog, "Reconnect now", "Open Pianos" and Back rules. A lesson Try keeps its
  progress (2 of 5 stays 2 of 5) and counts on once the piano opens again; a Try with a click stops it during the drop
  and starts its current check over with a fresh count-in, keeping its clean checks; a quiz stops its click too and
  restarts its current question from the beginning (fresh attempt and count-in, not rated; a quiz already passed or
  skipped moves on as usual). Input is ignored meanwhile. The lesson's other steps (Why, See, Use, Recap) keep working and show no dialog; a pedal tap is
  not heard until the piano is back. A lesson or quiz built without auto-connect ends in the plain disconnected state.

- Android's Bluetooth settings do not list a BLE MIDI link that an app opens without pairing (`dumpsys midi` still shows
  it connected), so the Pianos screen says so under the status line while a Bluetooth piano is connected.

## Still unverified (owner test T8 on the real piano)
- The scan and connect glue on a phone; whether the piano needs re-pairing after a drop; which error codes the
  scan reports in practice.
- `BLE_OPEN_TIMEOUT_MS`, the auto-connect backoff and the three-attempt hint are first guesses; the bonded list and the
  background release are checked by the owner's device check in `docs/ROADMAP.md`.
- Latency and jitter over BLE, and how often the link drops in a 60-minute session. The scan timeout and the three
  reconnect values are first guesses to revisit after that soak test.
