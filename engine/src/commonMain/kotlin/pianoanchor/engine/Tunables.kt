package pianoanchor.engine

/**
 * Every threshold the engine uses lives here, each with "Why:" and "Source:" in its KDoc.
 * Values are priors: tune them from the learner's own data.
 */
public object Tunables {
    /**
     * Notes whose onsets fall within this many milliseconds of a cluster's first note form one chord.
     *
     * Also: how early a bass note may come before a chord change and still count for it, and the grace for the last
     * chord in wait mode (a bass note up to this long after the last melody note still counts).
     *
     * Why: a chord is one physical gesture, so the window is absolute (not tempo-scaled, not widened
     * for beginners); a bass note that anticipates a change by less than one gesture belongs to it.
     *
     * Source: practice-mode scorers group chord tones within 50–90 ms; score-alignment research uses a
     * tighter 35 ms simultaneity threshold (Nakamura et al., ISMIR 2017). 90 ms suits beginners.
     */
    public const val CHORD_CLUSTER_MS: Int = 90

    /**
     * Largest System Exclusive payload (bytes between 0xF0 and 0xF7) the MIDI parser keeps; longer ones are discarded.
     *
     * Why: bounds memory if a device never sends 0xF7.
     *
     * Source: MIDI 1.0 sets no SysEx length limit; 64 KiB is far above any message the app reads (identity
     * replies and parameter reads are tens of bytes).
     */
    public const val SYSEX_MAX_BYTES: Int = 65_536

    /**
     * How long a Bluetooth LE MIDI scan runs, in milliseconds, before it stops by itself.
     *
     * Why: a piano that is on and free advertises often, so a short scan finds it; stopping early saves battery.
     *
     * Source: a surveyed open-source BLE MIDI app scans for 12 s; revisit after the T8 soak test.
     */
    public const val BLE_SCAN_TIMEOUT_MS: Long = 12_000

    /**
     * Wait before the first attempt to reopen a dropped Bluetooth LE MIDI device, in milliseconds; each further
     * attempt waits twice as long, up to [BLE_RECONNECT_MAX_MS].
     *
     * Why: a brief radio drop should recover quickly, without retrying in a tight loop.
     *
     * Source: initial guess; revisit after the T8 60-minute soak test.
     */
    public const val BLE_RECONNECT_INITIAL_MS: Long = 1_000

    /**
     * Longest wait between attempts to reopen a dropped Bluetooth LE MIDI device, in milliseconds.
     *
     * Why: caps the backoff so a piano that comes back is found soon, without hammering the Bluetooth stack.
     *
     * Source: initial guess; revisit after the T8 soak test.
     */
    public const val BLE_RECONNECT_MAX_MS: Long = 30_000

    /**
     * How long the app may sit in the background before it lets the Bluetooth piano go, in milliseconds.
     *
     * Why: a glance at Recents, the notification shade or a quick reply must not drop the piano (session 1, U10), while
     * a real exit still frees it for the phone and other apps within half a minute.
     *
     * Source: owner test session 1 (2026-12-06); the value is the spec's assumption, to tune on a device.
     */
    public const val BACKGROUND_RELEASE_GRACE_MS: Long = 30_000

    /**
     * Total backoff waiting, in milliseconds, after which the adapter stops trying to reopen a dropped Bluetooth LE
     * MIDI device: no attempt starts once the waits since the drop would add up to more than this (the time the
     * attempts themselves take is not counted).
     *
     * Why: covers briefly walking away from the piano, then stops draining the battery.
     *
     * Source: initial guess; revisit after the T8 soak test.
     */
    public const val BLE_RECONNECT_GIVE_UP_MS: Long = 300_000

    /**
     * How long, in milliseconds after the selected device drops, the note monitor waits for it to be open again before
     * it stops reconnecting and reports the device as unavailable.
     *
     * Why: the monitor cannot see when the adapter stops retrying. The adapter's [BLE_RECONNECT_GIVE_UP_MS] counts only
     * its waits, not its attempts (about 13 with this backoff, each up to [BLE_LISTED_TIMEOUT_MS] plus Android's open
     * time), so the monitor waits twice as long. Giving up late only shows "Reconnecting…" longer; giving up early
     * would hide a piano that came back. A USB piano unplugged that long is reported too, instead of waiting forever.
     *
     * Source: derived from [BLE_RECONNECT_GIVE_UP_MS]; revisit once the T8 soak test measures how long attempts take.
     */
    public const val MONITOR_RECONNECT_GIVE_UP_MS: Long = 2 * BLE_RECONNECT_GIVE_UP_MS

    /**
     * How long, in milliseconds, a Bluetooth LE MIDI device that Android reports as opened may take to show up in the
     * device list; if it doesn't, the open counts as failed and the handle is closed.
     *
     * Why: Android lists the device before it hands back the opened device, so this only bounds the rare case of a
     * link that drops in between; without it `connect` could wait forever.
     *
     * Source: initial guess, far above the expected delay of one main-looper callback; revisit after the T8 test.
     */
    public const val BLE_LISTED_TIMEOUT_MS: Long = 5_000

    /**
     * How long, in milliseconds, the adapter waits for Android to open a Bluetooth LE MIDI device before the connect
     * fails with `MidiDeviceUnavailableException`.
     *
     * Why: Android's own GATT connect times out only after about 30 s; 10 s is long enough for a piano that has just
     * been woken and short enough that a switched-off one does not stall Connect or the auto-connect retry loop.
     *
     * Source: initial guess; tune on the owner's device.
     */
    public const val BLE_OPEN_TIMEOUT_MS: Long = 10_000

    /**
     * Wait before the first retry, in milliseconds, after a whole round of auto-connect attempts failed; each further
     * round waits twice as long, up to [AUTO_CONNECT_RETRY_MAX_MS].
     *
     * Why: a piano that is switched on after the app opens is found within a few seconds.
     *
     * Source: owner decision in the auto-connect grill, 2026-11-29; initial guess.
     */
    public const val AUTO_CONNECT_RETRY_INITIAL_MS: Long = 3_000

    /**
     * Longest wait between auto-connect rounds, in milliseconds.
     *
     * Why: bounds radio and battery use while the piano is off; matches [BLE_RECONNECT_MAX_MS].
     *
     * Source: owner decision in the auto-connect grill, 2026-11-29; initial guess.
     */
    public const val AUTO_CONNECT_RETRY_MAX_MS: Long = 30_000

    /**
     * How many failed opens of one paired piano make auto-connect report it as failing, so the screens offer the
     * "remove it in Bluetooth settings" hint.
     *
     * Why: three failed opens of a piano that is switched on point to a stale bond (paired with another phone, or the
     * piano was reset), not to a passing radio problem.
     *
     * Source: owner decision in the auto-connect grill, 2026-11-29; starting value.
     */
    public const val AUTO_CONNECT_HINT_ATTEMPTS: Int = 3

    /**
     * How many lines the note monitor keeps in its live log (newest first); older lines are dropped.
     *
     * Why: enough to read back the last phrase played, while bounding the work of redrawing the log.
     *
     * Source: UI choice agreed in the note-monitor grill (2026-11-11).
     */
    public const val MONITOR_LOG_LINES: Int = 50

    /**
     * Longest note-monitor recording, in milliseconds after its first event; recording stops there with a notice.
     *
     * Why: bounds memory (a few MB of messages at most) while a fixture session lasts minutes.
     *
     * Source: agreed in the note-monitor grill (2026-11-11).
     */
    public const val MONITOR_RECORDING_MAX_MS: Long = 1_800_000

    /**
     * How long, in milliseconds after sending the MIDI Identity Request, the app waits for the Identity Reply before
     * it stores the piano without an identity.
     *
     * Why: a piano that answers does so within tens of milliseconds, and a short wait keeps connecting snappy; many
     * Bluetooth pianos never answer, so the wait is paid often.
     *
     * Source: MIDI 1.0 sets no deadline; initial guess (slice 1.5 spec), revisit after the hardware check.
     */
    public const val IDENTITY_REPLY_TIMEOUT_MS: Long = 1_000

    /**
     * Longest wait, in milliseconds after the NoteOn that completes a wait-mode passage, for the last notes to stop
     * sounding before the run is graded and saved; notes still sounding then end at this cap.
     *
     * Why: people usually lift within a second, so Results open at the natural moment; the cap only guards against a
     * stuck key, a lost NoteOff or a pedal left down.
     *
     * Source: product choice in the owner grill (no outside source).
     */
    public const val WAIT_MODE_RELEASE_TIMEOUT_MS: Long = 3_000

    /**
     * Lowest accuracy (0.0–1.0) of a wait-mode attempt graded `Band.CLEAN`.
     *
     * Why: "clean" should allow at most a rare slip on longer passages.
     *
     * Source: matches the M1 ≥ 95% classification bar; initial guess, tune from the learner's data.
     */
    public const val BAND_CLEAN_MIN_ACCURACY: Double = 0.95

    /**
     * Lowest accuracy (0.0–1.0) of a wait-mode attempt graded `Band.GOOD`; below it the band is `KEEP_PRACTISING`.
     *
     * Why: about one slip per five notes is still a run worth building on.
     *
     * Source: initial guess (slice 1.7 spec); tune from the learner's data.
     */
    public const val BAND_GOOD_MIN_ACCURACY: Double = 0.80

    /**
     * How long, in milliseconds, the practice screen's key strip flashes a pressed key as correct or wrong.
     *
     * Why: long enough to see which key was hit, short enough not to linger into the next note.
     *
     * Source: the Living Studio mock (slice 1.9 spec).
     */
    public const val KEY_FLASH_MS: Long = 260

    /**
     * Floor of the early/late band, in milliseconds: an onset further than max(this, [TIMING_TOLERANCE_BEAT_FRACTION]
     * of a beat) from where the tempo puts it is `EARLY` or `LATE`.
     *
     * Why: at fast tempos a fraction of a beat gets too tight for a beginner's hands; 60 ms stays lenient.
     *
     * Source: starting value, owner-agreed in the M1 grill; calibrated in M7.
     */
    public const val TIMING_TOLERANCE_MS: Long = 60

    /**
     * The early/late band as a fraction of a beat (a quarter note); the band is max([TIMING_TOLERANCE_MS], this).
     *
     * Why: at slow tempos the band grows with the beat; an eighth of a beat is clearly off, less is expressive.
     *
     * Source: starting value, owner-agreed in the M1 grill; calibrated in M7.
     */
    public const val TIMING_TOLERANCE_BEAT_FRACTION: Double = 0.125

    /**
     * [Strictness.GENTLE]'s timing floor in milliseconds (the [TIMING_TOLERANCE_MS] role).
     *
     * Why: 50% more room than Standard for a learner whose hands are still settling.
     *
     * Source: owner, M5 grill.
     */
    public const val GENTLE_TIMING_TOLERANCE_MS: Long = 90

    /**
     * [Strictness.GENTLE]'s early/late band as a fraction of a beat (the [TIMING_TOLERANCE_BEAT_FRACTION] role).
     *
     * Why: the same 50% more room as the millisecond floor, at slow tempos.
     *
     * Source: owner, M5 grill.
     */
    public const val GENTLE_TIMING_TOLERANCE_BEAT_FRACTION: Double = 0.1875

    /**
     * Lowest accuracy of a [Strictness.GENTLE] run graded `Band.CLEAN`.
     *
     * Why: a band step below Standard's [BAND_CLEAN_MIN_ACCURACY], so a couple of slips on a long passage still count.
     *
     * Source: owner, M5 grill.
     */
    public const val GENTLE_BAND_CLEAN_MIN_ACCURACY: Double = 0.90

    /**
     * Lowest accuracy of a [Strictness.GENTLE] run graded `Band.GOOD`.
     *
     * Why: a band step below Standard's [BAND_GOOD_MIN_ACCURACY].
     *
     * Source: owner, M5 grill.
     */
    public const val GENTLE_BAND_GOOD_MIN_ACCURACY: Double = 0.75

    /**
     * [Strictness.STRICT]'s timing floor in milliseconds (the [TIMING_TOLERANCE_MS] role).
     *
     * Why: a third tighter than Standard for a learner who wants clean timing.
     *
     * Source: owner, M5 grill.
     */
    public const val STRICT_TIMING_TOLERANCE_MS: Long = 40

    /**
     * [Strictness.STRICT]'s early/late band as a fraction of a beat (the [TIMING_TOLERANCE_BEAT_FRACTION] role).
     *
     * Why: the same one-third tighter band at slow tempos.
     *
     * Source: owner, M5 grill.
     */
    public const val STRICT_TIMING_TOLERANCE_BEAT_FRACTION: Double = 0.083

    /**
     * Lowest accuracy of a [Strictness.STRICT] run graded `Band.CLEAN`.
     *
     * Why: a band step above Standard's [BAND_CLEAN_MIN_ACCURACY]: almost no slips.
     *
     * Source: owner, M5 grill.
     */
    public const val STRICT_BAND_CLEAN_MIN_ACCURACY: Double = 0.98

    /**
     * Lowest accuracy of a [Strictness.STRICT] run graded `Band.GOOD`.
     *
     * Why: a band step above Standard's [BAND_GOOD_MIN_ACCURACY].
     *
     * Source: owner, M5 grill.
     */
    public const val STRICT_BAND_GOOD_MIN_ACCURACY: Double = 0.90

    /**
     * Semitones between the lowest melody note of a lead sheet and the hand split: notes below the split are left hand.
     *
     * Why: one semitone under the melody keeps a left hand that stays close under the tune from being read as melody.
     *
     * Source: owner decision, grill 2026-11-30 (chord fit).
     */
    public const val HAND_SPLIT_MARGIN_SEMITONES: Int = 1

    /**
     * A step whose gap from the previous step is at least this many times the expected gap (and at least
     * [HESITATION_MIN_MS]) is a `HESITATION`, not a late note.
     *
     * Why: a gap twice the expected one reads as a stop, not as a rushed or dragged note.
     *
     * Source: starting value, owner-agreed in the M1 grill; calibrated in M7.
     */
    public const val HESITATION_GAP_RATIO: Double = 2.0

    /**
     * Shortest gap before a step, in milliseconds, that can be a `HESITATION` (with [HESITATION_GAP_RATIO]).
     *
     * Why: at fast tempos a doubled gap is still short, and short gaps aren't stops.
     *
     * Source: starting value, owner-agreed in the M1 grill; calibrated in M7.
     */
    public const val HESITATION_MIN_MS: Long = 400

    /**
     * A softer key one or two semitones from a louder correct note, starting within this many milliseconds of it, is a
     * `MISTOUCH` (a brushed key), not an extra note.
     *
     * Why: a brushed neighbour key sounds almost together with the intended one.
     *
     * Source: starting value, owner-agreed in the M1 grill; calibrated in M7.
     */
    public const val MISTOUCH_WINDOW_MS: Long = 40

    /**
     * A note held (key down to key up) for less than this fraction of its written length is `TOO_SHORT`.
     *
     * Why: under half the written length is clearly clipped, not a phrasing choice.
     *
     * Source: starting value, owner-agreed in the M1 grill; calibrated in M7.
     */
    public const val NOTE_SHORT_RATIO: Double = 0.5

    /**
     * A note held (key down to key up) for more than this fraction of its written length is `TOO_LONG`.
     *
     * Why: over half again the written length is clearly held too long.
     *
     * Source: starting value, owner-agreed in the M1 grill; calibrated in M7.
     */
    public const val NOTE_LONG_RATIO: Double = 1.5

    /**
     * Length of one metronome click, in milliseconds: a sine burst that decays to near silence.
     *
     * Why: short enough to mark an instant, long enough to hear on phone speakers.
     *
     * Source: starting value; checked by ear on device.
     */
    public const val METRONOME_CLICK_MS: Long = 15

    /**
     * Pitch of the accented click on the first beat of each bar, in hertz.
     *
     * Why: higher than the other beats, so the bar can be heard.
     *
     * Source: starting value; checked by ear on device.
     */
    public const val METRONOME_ACCENT_HZ: Int = 1_500

    /**
     * Pitch of the click on every beat but the first of a bar, in hertz.
     *
     * Why: clear on small speakers.
     *
     * Source: starting value; checked by ear on device.
     */
    public const val METRONOME_BEAT_HZ: Int = 1_000

    /**
     * Length of each block of audio the metronome writes, in milliseconds.
     *
     * Why: a new pattern takes effect from the next block, so small blocks keep `start` and `stop` responsive.
     *
     * Source: starting value; checked by ear on device.
     */
    public const val METRONOME_CHUNK_MS: Long = 10

    /**
     * Where the scrolling staff's play line sits, as a fraction of the width right of the pinned clef, key and time
     * signature (measured from where they end).
     *
     * Why: some just-played notes stay visible with their marks, and most of the width shows what is coming. Measured
     * from the end of the pinned signs, not the staff's edge, so the history left of the line isn't hidden under them.
     *
     * Source: owner decision 2026-11-29.
     */
    public const val PLAY_LINE_FRACTION: Float = 0.25f

    /**
     * Seconds of music the scrolling staff shows to the right of the play line at the run's tempo.
     *
     * Why: a beginner's eye-hand span is short, about one to two bars at beginner tempos.
     *
     * Source: owner decision 2026-11-29.
     */
    public const val STAFF_LOOKAHEAD_S: Float = 3.0f

    /**
     * How long the scrolling staff takes to slide to the next step in Wait mode, in milliseconds.
     *
     * Why: long enough to follow with the eye as the right note or chord arrives, short enough to be settled before the
     * next note is read.
     *
     * Source: owner decision 2026-11-30 (port of the reference slide in #371).
     */
    public const val WAIT_SLIDE_MS: Int = 300

    /**
     * Where the reduced-motion still staff turns the page, as a fraction of the view width: when the moving marker
     * passes this point, the page jumps so the marker is back at `lineX`.
     *
     * Why: turn before the marker reaches the edge so the next notes are already on the new page; the marker returns
     * to the play-line spot learners know.
     *
     * Source: owner decision 2026-11-30 (spec #388).
     */
    public const val STILL_STAFF_TURN_FRACTION: Float = 0.85f

    /**
     * How many times per beat a tempo run moves the practice cursor and checks the clock (4 = every quarter beat).
     *
     * Why: fine enough that the cursor never looks late against a click, coarse enough to stay a few redraws per second
     * (the screen has no animation, so screenshots stay still).
     *
     * Source: starting value from the M1.4c spec; revisit after the device check.
     */
    public const val TEMPO_CURSOR_SUBDIVISIONS: Int = 4

    /**
     * How long, in milliseconds, after the key that starts a tempo run the first count-in click sounds.
     *
     * Why: the metronome queues audio a little ahead, so a click right at the key press could be skipped; this leaves
     * room without making the learner wait long.
     *
     * Source: starting value from the M1.4c spec; the metronome port documents a few tens of milliseconds of lead.
     */
    public const val TEMPO_COUNT_IN_LEAD_MS: Long = 200

    /**
     * The pulse tempo (beats per minute of the felt beat: a quarter in 4/4 and 3/4, a dotted quarter in 6/8) below
     * which a timed run counts in two bars instead of one.
     *
     * Why: at a slow pulse one bar passes in a few seconds and a learner needs longer to find the hands and the feel;
     * from 60 a bar lasts four seconds or less in 4/4 and one bar is enough to join in.
     *
     * Source: owner decision for the shared musical clock (2026-11-30, spec #358); revisit after learner testing.
     */
    public const val COUNT_IN_TWO_BARS_BELOW_PULSE_BPM: Int = 60

    /**
     * How long, in milliseconds, a timed run waits after it is armed (link delay measured, screen settled) before the
     * count-in starts by itself.
     *
     * Why: long enough to look from the phone to the keys and settle the hands, short enough that the run still feels
     * automatic.
     *
     * Source: owner decision 2026-11-25, to tune on device.
     */
    public const val TEMPO_AUTO_START_DELAY_MS: Long = 1200

    /**
     * How many silent timed takes (no key played) in a row the screen re-arms for before it pauses.
     *
     * Why: a take with nobody at the piano would otherwise count in, click and re-arm for ever, draining the battery
     * of a phone left on the music rest; two quiet takes show nobody is there.
     *
     * Source: owner device use, 2026-11-29.
     */
    public const val TEMPO_IDLE_TAKES_BEFORE_PAUSE: Int = 2

    /**
     * How long a Memory run on the Wait rung waits for a correct key before it offers "Back to Practice".
     *
     * Why: long enough to search memory for the next note, short enough that a learner who has really forgotten it is
     * not left staring at a blank staff.
     *
     * Source: initial guess (owner spec 2026-11-29), to tune on device.
     */
    public const val MEMORY_STUCK_MS: Long = 8_000

    /**
     * How many clean runs in a row on one rung climb the tempo ladder to the next rung.
     *
     * Why: expert practisers repeat a passage correctly several times in a row before raising the tempo; one clean run
     * can be luck, three is a habit, and teaching guidance gives three to five.
     *
     * Source: owner decision 2026-11-29 after research (Duke, Simmons & Cash 2009, "It's not how much; it's how").
     */
    public const val LADDER_CLEAN_RUNS: Int = 3

    /**
     * How long, in milliseconds, the climb banner ("3 clean! Next: 70 % · 63 BPM", "Clean · 1 of 3", the slips line)
     * stays over the staff before the next run arms or the spot loop starts.
     *
     * Why: long enough to read one line and reset the hands, short enough to keep the learner's flow.
     *
     * Source: owner decision 2026-11-29.
     */
    public const val LADDER_BANNER_MS: Long = 3_000

    /**
     * How many metronome clicks the latency calibration plays, warm-up included.
     *
     * Why: enough taps for a stable median in about 16 seconds at the calibration tempo.
     *
     * Source: starting value, owner-agreed in the M1 grill; calibrated in M7.
     */
    public const val CALIBRATION_CLICKS: Int = 16

    /**
     * The tempo of the calibration clicks, in beats per minute.
     *
     * Why: half a beat (500 ms) is wider than `CALIBRATION_MAX_OFFSET_MS`, so every accepted lag pairs with its own
     * click; still a comfortable tapping pace.
     *
     * Source: owner decision 2026-11-15 (was 90 BPM in the M1 grill); calibrated in M7.
     */
    public const val CALIBRATION_BPM: Int = 60

    /**
     * How many of the first calibration clicks are warm-up: their taps are ignored.
     *
     * Why: people lock onto a beat after a few clicks.
     *
     * Source: starting value, owner-agreed in the M1 grill; calibrated in M7.
     */
    public const val CALIBRATION_WARMUP_CLICKS: Int = 4

    /**
     * The fewest paired taps among the counted clicks for a calibration to be judged at all.
     *
     * Why: at least two thirds of the 12 counted clicks must have a tap (the spec author's choice).
     *
     * Source: starting value, owner-agreed in the M1 grill; calibrated in M7.
     */
    public const val CALIBRATION_MIN_TAPS: Int = 8

    /**
     * The largest median absolute deviation of the paired taps, in milliseconds, that a calibration accepts.
     *
     * Why: above this the taps were not locked to the beat, so their median says little about the piano. Careful
     * learners tapping to a click spread 20 to 35 ms on this measure, so 30 ms rejected normal people.
     *
     * Source: owner hardware check 2026-11-15 (ADR 0025), which raised it from 30 ms; calibrated in M7.
     */
    public const val CALIBRATION_MAX_SPREAD_MS: Long = 45

    /**
     * The largest latency offset, in milliseconds either way, that a calibration stores.
     *
     * Why: beyond this the link or the setup is wrong; better not to store it.
     *
     * Source: starting value, owner-agreed in the M1 grill; calibrated in M7.
     */
    public const val CALIBRATION_MAX_OFFSET_MS: Long = 400

    /**
     * How long calibration keeps reading after the last click's half beat, so a tap timestamped in time but
     * delivered late still counts.
     *
     * Why: Bluetooth MIDI devices send events at connection intervals of 7.5-30 ms and may buffer a few of them;
     * 200 ms covers that with margin and keeps the result immediate.
     *
     * Source: the BLE MIDI specification's connection-interval range, plus an owner decision in the grill.
     */
    public const val CALIBRATION_LAST_TAP_GRACE_MS: Long = 200

    /**
     * Recall probability the scheduler aims for when it picks the next review: an item is due when its
     * retrievability falls to this.
     *
     * Why: the standard FSRS balance between review workload and how much is remembered.
     *
     * Source: owner-agreed in the M2 grill; the FSRS default (py-fsrs `desired_retention` 0.9).
     */
    public const val DESIRED_RETENTION: Double = 0.90

    /**
     * Longest interval the scheduler hands out, in days (100 years).
     *
     * Why: no practical cap, so a very stable item is never forced back early; it only bounds the arithmetic.
     *
     * Source: py-fsrs default `maximum_interval` (36500), the reference the vectors come from.
     */
    public const val MAX_INTERVAL_DAYS: Int = 36_500

    /**
     * The learner day starts at this local hour (0-23): a run before it belongs to the previous day.
     *
     * Why: late-night practice still belongs to the evening's day.
     *
     * Source: starting value, owner-agreed in the M2 grill; calibrated in M7.
     */
    public const val LEARNER_DAY_START_HOUR: Int = 4

    /**
     * The fewest CLEAN cold checks, on distinct days, before a skill counts as learned.
     *
     * Why: one fully clean run is still required.
     *
     * Source: owner decision 2026-11-15 after the #73 simulation (was 2); calibrated in M7.
     */
    public const val LEARNED_MIN_CLEAN_COLD_CHECKS: Int = 1

    /**
     * The fewest recalled (Hard or Good) cold checks, on distinct days, before a skill counts as learned.
     *
     * Why: two separate recalls show it wasn't luck, while small slips no longer block a skill's dependants for
     * months.
     *
     * Source: owner decision 2026-11-15 after the #73 simulation; calibrated in M7.
     */
    public const val LEARNED_MIN_RECALLED_COLD_CHECKS: Int = 2

    /**
     * The fewest unaided recalled (Hard or Good) cold checks, on distinct days, before a skill counts as learned.
     *
     * Why: one unaided pass shows the skill holds without help.
     *
     * Source: owner, M5 grill (M5 exit check).
     */
    public const val LEARNED_MIN_UNAIDED_CHECKS: Int = 1

    /**
     * The least FSRS stability, in days, a skill needs to count as learned.
     *
     * Why: FSRS expects it to last days, not hours.
     *
     * Source: starting value, owner-agreed in the M2 grill; calibrated in M7.
     */
    public const val LEARNED_MIN_STABILITY_DAYS: Double = 3.0

    /**
     * The FSRS stability, in days, at which recalled cold checks alone (at least
     * [LEARNED_MIN_RECALLED_COLD_CHECKS], none of them clean) make a skill learned.
     *
     * Why: a skill recalled every time with small slips, whose memory already lasts weeks, is known well enough to
     * unlock its dependants; without this, one unlucky skill locked a third of the #73 simulation's graph.
     *
     * Source: Anki's "mature" card threshold (an interval of 21 days or more); owner request 2026-11-15 after the
     * #73 simulation; calibrated in M7.
     */
    public const val LEARNED_MATURE_STABILITY_DAYS: Double = 21.0

    /**
     * The most new skills the plan introduces on one learner day, counting those already introduced that day.
     *
     * Why: new material stays digestible in a 15-20 minute session.
     *
     * Source: starting value, owner-agreed in the M2 grill; calibrated in M7.
     */
    public const val MAX_NEW_PER_DAY: Int = 2

    /**
     * The most due skills the plan offers on one learner day; the overflow waits for later days.
     *
     * Why: reviews fit the same 15-20 minute session.
     *
     * Source: starting value, owner-agreed in the M2 grill; calibrated in M7.
     */
    public const val MAX_DUE_PER_DAY: Int = 12

    /**
     * The share of the daily budget Today gives to the review (cold open) segment.
     *
     * Why: review first and short: memory fades fastest overnight.
     *
     * Source: starting value, owner, M4 grill: the mock's 30-minute plan without Free; calibrated in M7;
     * scaled down for the sight-reading share, owner decision 2026-11-24.
     */
    public const val SESSION_SHARE_REVIEW: Double = 0.18

    /**
     * The share of the daily budget Today gives to the new lesson segment.
     *
     * Why: new material needs the most focused time.
     *
     * Source: starting value, owner, M4 grill: the mock's 30-minute plan without Free; calibrated in M7;
     * scaled down for the sight-reading share, owner decision 2026-11-24.
     */
    public const val SESSION_SHARE_LESSON: Double = 0.32

    /**
     * The share of the daily budget Today gives to the song segment.
     *
     * Why: motivation and tempo work.
     *
     * Source: starting value, owner, M4 grill: the mock's 30-minute plan without Free; calibrated in M7;
     * scaled down for the sight-reading share, owner decision 2026-11-24.
     */
    public const val SESSION_SHARE_SONG: Double = 0.27

    /**
     * The share of the daily budget Today gives to the ear segment.
     *
     * Why: short daily ear practice beats a long weekly one.
     *
     * Source: owner, M4 grill: the mock's 30-minute plan without Free; calibrated in M7;
     * scaled down for the sight-reading share, owner decision 2026-11-24.
     */
    public const val SESSION_SHARE_EAR: Double = 0.13

    /**
     * The share of the daily budget Today gives to the sight-reading card.
     *
     * Why: one short unseen exercise a day is enough to keep the staircase moving without crowding out the lesson.
     *
     * Source: owner decision 2026-11-24 (M6.2 grill); calibrated in M7.
     */
    public const val SESSION_SHARE_SIGHT: Double = 0.10

    /**
     * The minutes one ear skill takes in the ear segment; it sets how many ear skills the ear card lists.
     *
     * Why: one ear review is a set of 4 short items.
     *
     * Source: owner, M4 grill: a set of 4 per review.
     */
    public const val EAR_MINUTES_PER_SKILL: Int = 1

    /**
     * How many items one ear review draws.
     *
     * Why: one draw is too noisy (a 50% guess rate on 2 choices).
     *
     * Source: owner, M4 grill.
     */
    public const val EAR_ITEMS_PER_REVIEW: Int = 4

    /**
     * How many times the learner may replay one ear item.
     *
     * Why: hear it again without turning it into a memory test.
     *
     * Source: owner, M4 grill.
     */
    public const val EAR_MAX_REPLAYS: Int = 2

    /**
     * How many answers one ear item allows in total.
     *
     * Why: one second chance, then the answer is shown.
     *
     * Source: owner, M4 grill.
     */
    public const val EAR_MAX_ANSWERS: Int = 2

    /**
     * How many times a draw is repeated to get an item not yet in the set, before an equal one is accepted.
     *
     * Why: sets of a skill with few possible items (echo one note has five) can't always avoid repeats; a bounded
     * retry keeps drawing finite while making repeats rare.
     *
     * Source: engineering choice, moved from EarViewModel in the M4 cleanup.
     */
    public const val EAR_MAX_REDRAWS: Int = 20

    /**
     * The fewest items of a set that must end right (first try or recovered) for the band GOOD.
     *
     * Why: 3 of 4 right in the end is "recalled with slips".
     *
     * Source: owner, M4 grill.
     */
    public const val EAR_GOOD_MIN_RIGHT: Int = 3

    /**
     * How long a chord of an ear item is held, in milliseconds.
     *
     * Why: a chord needs longer than a single note to judge its quality.
     *
     * Source: starting value.
     */
    public const val EAR_CHORD_LENGTH_MS: Long = 800

    /**
     * The gap between the starts of the notes the app plays (onboarding's C, E and G; an ear item), in milliseconds.
     *
     * Why: 500 ms gives a clear, unhurried arpeggio on any piano.
     *
     * Source: starting value; the mock's pacing.
     */
    public const val PLAYBACK_NOTE_GAP_MS: Long = 500

    /**
     * How long each played note is held before its NoteOff, in milliseconds.
     *
     * Why: shorter than [PLAYBACK_NOTE_GAP_MS], so the three notes sound apart, yet long enough to ring.
     *
     * Source: starting value; the mock's pacing.
     */
    public const val PLAYBACK_NOTE_LENGTH_MS: Long = 400

    /**
     * The velocity of the notes the app plays to the piano.
     *
     * Why: a medium-soft touch (80 of 127) is clearly audible without startling the learner on any piano.
     *
     * Source: starting value; the mock's pacing.
     */
    public const val PLAYBACK_VELOCITY: Int = 80

    /**
     * How long the onboarding waits for a first note, in milliseconds, before it offers the piano list.
     *
     * Why: a piano that is on and connected sends a note within seconds of a key press; a long silence means it
     * isn't connected, and the Pianos screen is where to find out why.
     *
     * Source: starting value; the mock's pacing.
     */
    public const val ONBOARDING_CONNECT_HINT_MS: Long = 30_000

    /**
     * How long, in milliseconds, a Bluetooth piano that dropped may take to come back before the app treats it as
     * gone: the device list keeps it for this long, and its open note stream waits this long for the reopen.
     *
     * Why: Android's Bluetooth MIDI link to some pianos times out about 2 s after Android tightens its connection
     * interval, and the adapter reopens it within a few seconds; without a grace period every screen sees the piano
     * vanish and return (the onboarding line flickers, a run in progress loses its note stream) while nothing is wrong.
     *
     * Source: owner's hardware check (Pixel, Android 17, FRP-NUVOLA EX MIDI): drop to reopen took 1 to 3 s; starting
     * value with headroom over [BLE_RECONNECT_INITIAL_MS] plus the reopen.
     */
    public const val BLE_DROP_GRACE_MS: Long = 5_000

    /**
     * How many missed echo attempts the onboarding allows before it offers Skip.
     *
     * Why: three tries are fair for a first chord, and a learner who can't get it (or whose piano doesn't answer
     * as expected) must not be stuck on the second step.
     *
     * Source: spec #80; starting value, the mock's pacing.
     */
    public const val ONBOARDING_MISSES_BEFORE_SKIP: Int = 3

    /**
     * How many stray notes before the C the onboarding's echo check forgives.
     *
     * Why: a first key press on an unfamiliar piano is often a wrong one; forgiving one keeps the first success
     * easy without accepting any random run of notes.
     *
     * Source: spec #80; starting value, the mock's pacing.
     */
    public const val ONBOARDING_ECHO_MAX_STRAY_NOTES: Int = 1

    /**
     * How long a received key lights up on the onboarding echo's keyboard, in milliseconds.
     *
     * Why: long enough to see while looking from the keys to the screen, short enough that repeated notes stay
     * distinct.
     *
     * Source: owner test session 1 (2026-12-06, U01); to tune on device.
     */
    public const val ECHO_FLASH_MS: Long = 400

    /**
     * How many clean runs in a row move a passage's key hints one level down (or keep-practising runs one level up).
     *
     * Why: two clean runs show the passage holds without the cue, and one lucky run doesn't fade it.
     *
     * Source: spec #132; owner, M5 grill.
     */
    public const val HINT_FADE_RUNS: Int = 2

    /**
     * How many of a passage's latest attempts the hint level is worked out from.
     *
     * Why: enough runs to settle the level many times over, with a bounded read.
     *
     * Source: spec #132; starting value.
     */
    public const val HINT_FADE_HISTORY: Int = 50

    /**
     * Factor on the learner's median step gap that gives the delay before a Delayed hint.
     *
     * Why: half again the learner's usual gap before helping, so a normal pause never triggers the hint.
     *
     * Source: spec #132; owner, M5 grill (the mock's "after your usual pause").
     */
    public const val HINT_DELAY_FACTOR: Double = 1.5

    /**
     * How many of a passage's latest runs the median step gap is taken over.
     *
     * Why: recent enough to track progress, with enough steps for a stable median.
     *
     * Source: spec #132; starting value.
     */
    public const val HINT_DELAY_RUNS: Int = 5

    /**
     * The shortest Delayed-hint delay, in milliseconds.
     *
     * Why: never flash the hint for a fluent player.
     *
     * Source: spec #132; owner, M5 grill.
     */
    public const val HINT_DELAY_MIN_MS: Long = 800

    /**
     * The longest Delayed-hint delay, in milliseconds.
     *
     * Why: never leave a beginner stuck without help.
     *
     * Source: spec #132; owner, M5 grill.
     */
    public const val HINT_DELAY_MAX_MS: Long = 3_000

    /**
     * The Delayed-hint delay before the passage has any history, in milliseconds.
     *
     * Why: a middle value between the clamps for a learner we know nothing about yet.
     *
     * Source: spec #132; owner, M5 grill.
     */
    public const val HINT_DELAY_DEFAULT_MS: Long = 1_500

    /**
     * How many consecutive bars a spot loop repeats.
     *
     * Why: long enough for musical context, short enough to repeat quickly.
     *
     * Source: owner, M5 grill (spec #134).
     */
    public const val SPOT_LOOP_BARS: Int = 2

    /**
     * How many CLEAN spot loops in a row end a spot loop and offer the full passage again.
     *
     * Why: two clean loops in a row show the fix holds.
     *
     * Source: owner, M5 grill (spec #134).
     */
    public const val SPOT_LOOP_CLEAN_TARGET: Int = 2

    /**
     * How many loop takes in a row without a clean one a Today guided step allows before it offers a slower loop.
     *
     * Why: three failed short loops in a row means the spot needs a simpler version, not more of the same; it keeps
     * frustration bounded.
     *
     * Source: owner decision 2026-11-30 (spec #363).
     */
    public const val GUIDED_REPAIR_TRIES: Int = 3

    /**
     * The longest a concept card field (what, why, how, when) may be, in characters.
     *
     * Why: a field must fit two lines of the landscape card column at the default font scale.
     *
     * Source: the course screen sketch (`docs/course/beginner-course.md`), a starting value.
     */
    public const val CONCEPT_CARD_FIELD_MAX_CHARS: Int = 120

    /**
     * How long every card animation loops, in milliseconds, before its rest ([CARD_SCENE_REST_MS]).
     *
     * Why: the course doc asks for 3-5 s, and one fixed length keeps every card's rhythm the same.
     *
     * Source: `docs/course/beginner-course.md`.
     */
    public const val CARD_SCENE_LOOP_MS: Int = pianoanchor.core.model.CARD_SCENE_LOOP_MS

    /**
     * How long a card animation rests with everything faded after its loop, in milliseconds.
     *
     * Why: a beat of stillness so the loop reads as a loop.
     *
     * Source: a starting value.
     */
    public const val CARD_SCENE_REST_MS: Int = 600

    /**
     * How long every cue of a card animation fades in and out, in milliseconds.
     *
     * Why: quick enough to feel crisp, slow enough not to flash.
     *
     * Source: Material motion short durations.
     */
    public const val CARD_SCENE_FADE_MS: Int = 150

    /**
     * How long a key strip's letters (and a target band grown to hold them) fade in once the note labels have loaded,
     * in milliseconds.
     *
     * Why: the letters arrive just after the screen opens, so they ease in instead of popping in mid-frame.
     *
     * Source: matches the app's one motion length for appearing elements (`CARD_SCENE_FADE_MS`).
     */
    public const val KEY_LETTERS_FADE_MS: Int = 150

    /**
     * The longest caption of a card animation, in characters.
     *
     * Why: fits the lesson's left pane at font scale 2.0.
     *
     * Source: a starting value.
     */
    public const val CARD_SCENE_CAPTION_MAX_CHARS: Int = pianoanchor.core.model.CARD_SCENE_CAPTION_MAX_CHARS

    /**
     * The longest description of a card animation, in characters.
     *
     * Why: TalkBack reads it like a card field, so it shares [CONCEPT_CARD_FIELD_MAX_CHARS]'s limit.
     *
     * Source: [CONCEPT_CARD_FIELD_MAX_CHARS].
     */
    public const val CARD_SCENE_DESCRIPTION_MAX_CHARS: Int = pianoanchor.core.model.CARD_SCENE_DESCRIPTION_MAX_CHARS

    /**
     * How many beats a whole run's median onset deviation must reach for Results to say the run started early or late.
     *
     * Why: a whole run half a beat or more off means the start was missed, not uneven playing.
     *
     * Source: the owner's first timed run (shifted about 1.4 beats); a starting value.
     */
    public const val RESULTS_SHIFT_BEATS: Double = 0.5

    /**
     * The share of notes held right (percent) below which Results say the notes were short or long.
     *
     * Why: below this, note length is the main problem worth a sentence.
     *
     * Source: a starting value, to be tuned from dogfood.
     */
    public const val RESULTS_HELD_RIGHT_MIN_PERCENT: Int = 70

    /**
     * The share of a Try hold's length the learner may fall short by and still pass (fraction of the full length).
     *
     * Why: beginners let go a little early, and a hold that is 85% long shows they counted.
     *
     * Source: a starting value.
     */
    public const val TRY_HOLD_TOLERANCE: Double = 0.15

    /**
     * How far a tap of a rhythm Try may stray from where the pattern puts it, each side, as a fraction of an eighth
     * note (a half beat; 175 ms at 60 BPM).
     *
     * Why: loose enough for a beginner's wobble, tight enough that one tap per click or a dotted rhythm
     * played even (each an error of a whole eighth, nearly three times the window) fails.
     *
     * Source: owner's choice in the grill (2026-11-25); a beginner's tapping spread of roughly 50-100 ms at slow
     * tempi is well inside it.
     */
    public const val TRY_RHYTHM_TOLERANCE: Double = 0.35

    /**
     * The loudest velocity (MIDI 1-127) that counts as the soft press of the soft-then-loud Try.
     *
     * Why: a clear gap below the playback velocity (80).
     *
     * Source: a starting value, tuned on the owner's piano.
     */
    public const val TRY_SOFT_MAX_VELOCITY: Int = 60

    /**
     * The quietest velocity (MIDI 1-127) that counts as the loud press of the soft-then-loud Try.
     *
     * Why: a clear gap above the playback velocity (80).
     *
     * Source: a starting value, tuned on the owner's piano.
     */
    public const val TRY_LOUD_MIN_VELOCITY: Int = 85

    /**
     * How many velocity points the beat-1 presses must beat the other presses by, on average, in the stress Try.
     *
     * Why: an audible accent.
     *
     * Source: a starting value.
     */
    public const val TRY_STRESS_MIN_DELTA: Int = 12

    /**
     * How long the lesson screen shows the "✓" after a Try is passed, before it moves on to Use, in milliseconds.
     *
     * Why: long enough to see the tick, short enough to keep the lesson flowing.
     *
     * Source: a starting value.
     */
    public const val LESSON_TRY_DONE_PAUSE_MS: Long = 800

    /**
     * How many clean checks in a row a lesson's Try needs before it passes (a wrong key starts the count again).
     *
     * Why: three in a row shows the action is reliable, not luck.
     *
     * Source: owner decision 2026-11-25 (the common "three in a row" teaching rule).
     */
    public const val LESSON_TRY_REPS: Int = 3

    /**
     * The clean checks in a row a long Try needs ([LESSON_TRY_LONG_NOTES] or more notes, e.g. "every C").
     *
     * Why: a long check is already many correct notes in a row; three of them would be tedious.
     *
     * Source: owner decision 2026-11-25.
     */
    public const val LESSON_TRY_REPS_LONG: Int = 2

    /**
     * How many notes make a Try "long" (it then needs [LESSON_TRY_REPS_LONG] clean checks).
     *
     * Why: the shortest check that is already a run of notes (the 8 C keys of "every C" and the 9-note scale) is long;
     * a chord or a three-note sequence is not.
     *
     * Source: owner decision 2026-11-25.
     */
    public const val LESSON_TRY_LONG_NOTES: Int = 6

    /**
     * The velocity (MIDI 1-127) of a soft key in the lesson's See demos (soft-then-loud, the unaccented beats of the
     * stress check).
     *
     * Why: well below the soft limit of the Try ([TRY_SOFT_MAX_VELOCITY]), so the learner hears what soft is.
     *
     * Source: a starting value.
     */
    public const val LESSON_DEMO_SOFT_VELOCITY: Int = 40

    /**
     * The velocity (MIDI 1-127) of a loud key in the lesson's See demos (soft-then-loud, the accented beat 1).
     *
     * Why: well above the loud limit of the Try ([TRY_LOUD_MIN_VELOCITY]), so the accent is plain to hear.
     *
     * Source: a starting value.
     */
    public const val LESSON_DEMO_LOUD_VELOCITY: Int = 100

    /**
     * The most review quizzes Today's warm-up offers in one day.
     *
     * Why: the warm-up stays about a minute.
     *
     * Source: the owner's decision.
     */
    public const val QUIZ_MAX_PER_DAY: Int = 3

    /**
     * Staff-note cards per warm-up note round.
     *
     * Why: about 20 s, the length of one review quiz.
     *
     * Source: owner decision 2026-12-06 (pilot).
     */
    public const val NOTE_ROUND_CARDS: Int = 3

    /**
     * Days without a note round before one is offered even if not due.
     *
     * Why: reading fades fast early on.
     *
     * Source: spec assumption (issue 537).
     */
    public const val NOTE_ROUND_GAP_DAYS: Int = 2

    /**
     * First note rounds with middle C and treble G labelled on the mini staff.
     *
     * Why: a fading crutch, as the board drew it.
     *
     * Source: board "Flashcards on the piano".
     */
    public const val NOTE_LANDMARK_ROUNDS: Int = 3

    /** Why: Two adjacent semitones may be playing slips. Source: Owner decision, 2026-11-30. */
    public const val START_KEY_MARGIN_SEMITONES: Int = 3

    /** Why: A longer hold is playing or resting a hand. Source: Owner decision, 2026-11-30. */
    public const val START_KEY_MAX_HOLD_MS: Long = 1_000

    /** Why: One retry before a fresh phrase. Source: Owner decision, 2026-11-30. */
    public const val SKILL_CHECK_TAKES_PER_DAY: Int = 2

    /** Why: Most level-three phrases contain a mid-bar rest entry. Source: Initial bound from the rest-check spec. */
    public const val SKILL_CHECK_SEED_TRIES: Int = 8

    /** Why: Four bars at 70% speed fit in one minute. Source: Initial estimate from the rest-check spec. */
    public const val SKILL_CHECK_MINUTES: Int = 1

    /** Why: This level introduces quarter rests and whole notes. Source: Owner decision, 2026-11-30. */
    public const val SKILL_CHECK_REST_SIGHT_LEVEL: Int = 3

    /**
     * The click tempo, in beats per minute, of the review quizzes that use one (hold, clicks, beat-1 accent).
     *
     * Why: one click a second keeps every clicked quiz, count-in included, within QUIZ_SECONDS.
     *
     * Source: the quiz spec (#195).
     */
    public const val QUIZ_BPM: Int = 60

    /**
     * The time one review quiz is budgeted, in seconds; Today's Quizzes card takes `ceil(count * this / 60)` minutes.
     *
     * Why: the upper bound of "10-20 s" in the course doc, so the budget never runs short.
     *
     * Source: `docs/course/beginner-course.md`, "Review".
     */
    public const val QUIZ_SECONDS: Int = 20

    /**
     * The keys a "play every" quiz searches (MIDI notes, inclusive).
     *
     * Why: three octaves around middle C keep "play every F" to 3-4 targets, within 20 s.
     *
     * Source: a starting value.
     */
    public val QUIZ_RANGE: IntRange = 48..84

    /**
     * How many Identity Requests the automatic link measurement sends; it keeps the smallest round trip.
     *
     * Why: the smallest of several round trips is the one with the least queueing, so closest to the true link delay;
     * eight take about 0.3 s on a Bluetooth link.
     *
     * Source: starting value, owner-approved 2026-11-24 (ADR 0025); the owner's probe had min 21 ms, median 33 ms.
     */
    public const val CALIBRATION_PING_COUNT: Int = 8

    /**
     * How long, in milliseconds, the automatic link measurement waits for one Identity Reply before it gives up.
     *
     * Why: a piano that answers does so within tens of milliseconds; one that is silent once stays silent, and
     * the wait is paid before a timed run starts.
     *
     * Source: starting value, owner-approved 2026-11-24 (ADR 0025).
     */
    public const val CALIBRATION_PING_TIMEOUT_MS: Long = 300

    /**
     * The link delay assumed for a Bluetooth LE piano that does not answer the Identity Request, in milliseconds
     * (USB and other transports assume 0).
     *
     * Why: Bluetooth MIDI adds one connection interval or more before a note arrives.
     *
     * Source: owner's probe 2026-11-15 (ADR 0025): one-way 10 to 16 ms; starting value, owner-approved 2026-11-24.
     */
    public const val CALIBRATION_BLE_DEFAULT_MS: Long = 15

    /**
     * How many bars a sight-reading exercise has.
     *
     * Why: short enough to read at one glance, long enough for a phrase.
     *
     * Source: owner decision 2026-11-24.
     */
    public const val SIGHT_BARS: Int = 4

    /**
     * How many clean first plays in a row move the sight-reading staircase up one level (one KEEP_PRACTISING
     * moves it down one).
     *
     * Why: a 2-up/1-down staircase settles near 70% clean first plays, hard enough to stretch and easy enough to
     * keep going.
     *
     * Source: Levitt (1971), transformed up-down methods.
     */
    public const val SIGHT_UP_STREAK: Int = 2

    /**
     * The written tempo of a sight-reading exercise, in quarter notes per minute.
     *
     * Why: a placeholder: sight-reading runs in wait mode, which ignores tempo, but a passage must state one.
     *
     * Source: matches the course's slow default.
     */
    public const val SIGHT_TEMPO_BPM: Int = 72

    /**
     * The longest silence, in milliseconds, between one legato note coming up and the next going down.
     *
     * Why: a silence shorter than this between two slow notes still sounds joined to a beginner's ear.
     *
     * Source: starting value, owner decision 2026-11-28, tune on device.
     */
    public const val TRY_LEGATO_MAX_GAP_MS: Long = 80

    /**
     * The longest, in milliseconds, a legato note may still be held after the next one has gone down.
     *
     * Why: pianists' legato overlaps are tens of ms; longer than this the two notes audibly blur.
     *
     * Source: starting value; published legato key-overlap measurements report short overlaps; tune on device.
     */
    public const val TRY_LEGATO_MAX_OVERLAP_MS: Long = 150

    /**
     * The longest a staccato note may be held, as a fraction of a beat: the key must come up before it.
     *
     * Why: a staccato note sounds for about half its value or less.
     *
     * Source: common teaching practice, the usual "half the written value" rule of thumb.
     */
    public const val TRY_STACCATO_MAX_HOLD_FRACTION: Double = 0.5

    /**
     * How long, in milliseconds, the sound must ring on with the pedal down after the last key came up (the pedal
     * hold Try).
     *
     * Why: long enough to hear the sound carry on after the hands leave the keys.
     *
     * Source: owner decision 2026-11-28, tune on device.
     */
    public const val TRY_PEDAL_RING_MS: Long = 1_000

    /**
     * The longest, in milliseconds, between a new chord's first note and the pedal going down again after its change.
     *
     * Why: the change belongs right after the chord; later the old chord blurs into the new one.
     *
     * Source: starting value, legato pedalling as taught; tune on device.
     */
    public const val TRY_PEDAL_CHANGE_MAX_MS: Long = 600

    /**
     * The sustain-pedal value (controller 64) at or above which the pedal counts as down.
     *
     * Why: the midpoint of MIDI's on/off range, so a half-pressed pedal does not count as down.
     *
     * Source: MIDI 1.0 controller 64 convention (64 and above is on).
     */
    public const val PEDAL_DOWN_VALUE: Int = 64

    /**
     * The sustain-pedal value below which a pedal that was down counts as up again.
     *
     * Why: lower than [PEDAL_DOWN_VALUE], so a half-pedal wobble between the two does not count twice.
     *
     * Source: hysteresis is our choice; MIDI only fixes the 64 midpoint.
     */
    public const val PEDAL_UP_VALUE: Int = 32

    /**
     * The longest a pedal press may last, in milliseconds, and still be a tap that means "continue".
     *
     * Why: a deliberate tap is quick; holding the pedal is music.
     *
     * Source: owner decision 2026-11-25, to tune on device.
     */
    public const val PEDAL_TAP_MAX_MS: Long = 600

    /**
     * How long a lesson's Why step (and a See step with nothing to hear) waits before it moves on by itself, in
     * milliseconds.
     *
     * Why: one loop of the card animation (4000 ms) plus its rest (600 ms), so the learner sees it once through.
     *
     * Source: `docs/ui/living-studio.md`, the concept card's animation.
     */
    public const val LESSON_WHY_AUTO_MS: Long = 4_600

    /**
     * How long a lesson's Use step shows its title before Practice opens by itself, in milliseconds.
     *
     * Why: time to read what is about to be played.
     *
     * Source: a starting value.
     */
    public const val LESSON_AUTO_OPEN_MS: Long = 1_500

    /**
     * How long the card between two session steps counts down before it opens the next step, in seconds.
     *
     * Why: long enough to breathe and reposition the hands, short enough to stay in flow.
     *
     * Source: owner decision 2026-11-25 (DecideNext).
     */
    public const val SESSION_NEXT_COUNTDOWN_S: Int = 10

    /**
     * How many leading units hold the basics every early piece uses, so a song never names them as its reason.
     *
     * Why: Units 0 and 1 (the piano, then five-finger tunes) are in every early piece, so naming them says nothing.
     *
     * Source: owner decision, grill 2026-11-30.
     */
    public const val BASIC_UNITS: Int = 2

    /**
     * The most pauses a learner can have unused at once: a paused week never breaks the weekly streak.
     *
     * Why: covers a trip or an illness without making the streak meaningless.
     *
     * Source: owner decision 2026-11-25 (DecidePause).
     */
    public const val WEEK_PAUSES_MAX: Int = 2

    /**
     * Weeks after a pause was used before it comes back.
     *
     * Why: about one pause per month.
     *
     * Source: owner decision 2026-11-25.
     */
    public const val WEEK_PAUSE_REFILL_WEEKS: Int = 4

    /**
     * Weeks of practice days one read for the weekly streak covers; a streak that fills the window is read again one
     * window further back.
     *
     * Why: most streaks end within half a year, so one read usually settles it; longer streaks read further in steps.
     *
     * Source: our choice, 2026-11-28.
     */
    public const val STREAK_READ_WEEKS: Int = 26

    /**
     * How far, in dp, a finger of the lesson's See hand moves down into its key while the key sounds.
     *
     * Why: a visible press without the finger leaving its key.
     *
     * Source: design board R2 (Piano Coach Mockup, Lesson).
     */
    public const val HAND_PRESS_DEPTH_DP: Int = 4

    /**
     * How long the See hand stays after the last press, in milliseconds, before it fades and the "Your turn" cue shows.
     *
     * Why: lets the last press register before the cue.
     *
     * Source: design board R2 (Piano Coach Mockup, Lesson).
     */
    public const val HAND_HOLD_AFTER_MS: Long = 600

    /**
     * How long the See hand takes to fade out after its hold, in milliseconds; See waits for it before Try.
     *
     * Why: the hand's fade-out after the hold, now shared with the wait before Try.
     *
     * Source: moved, unchanged, from the See hand's private fade length.
     */
    public const val HAND_FADE_MS: Long = 300

    /**
     * How long the "Your turn" cue shows after the hand has faded, in milliseconds, before See moves on to Try.
     *
     * Why: long enough to read "Your turn" before the Try appears.
     *
     * Source: owner decision 2026-11-28, tune on device.
     */
    public const val HAND_YOUR_TURN_MS: Long = 800

    /**
     * The most white keys a See demo may span for the hand to show: one hand position, no finger crossing.
     *
     * Why: five fingers cover five white keys; a wider demo would need a position change the hand can't draw.
     *
     * Source: the five-finger position of beginner method books.
     */
    public const val HAND_MAX_WHITE_SPAN: Int = 5

    /**
     * The longest take, in milliseconds, "Day 1 vs today" replays; later notes are dropped and a crossing one is cut.
     *
     * Why: pieces in courses 1-2 are under two minutes, so the cap only stops a stuck run from playing for ever.
     *
     * Source: course content lengths.
     */
    public const val TAKE_REPLAY_MAX_MS: Long = 120_000

    /**
     * How many of a piece's latest full runs the Songs "Takes" sheet lists (Day 1 is pinned on top of them).
     *
     * Why: enough to hear a week or two of progress; a longer list scrolls past what anyone compares.
     *
     * Source: owner decision 2026-11-28.
     */
    public const val TAKES_LIST_SIZE: Int = 10

    /**
     * The lowest root of a play-along chord, as a MIDI note: a chord's root sounds in the octave from here (C3 to B3).
     *
     * Why: roots from C3 to B3 keep the chords below a right-hand melody around C4 to G5, so the backing never covers
     * the notes the learner plays.
     *
     * Source: voicing convention for accompaniment.
     */
    public const val BACKING_LOWEST_ROOT: Int = 48

    /**
     * The velocity of the play-along chords.
     *
     * Why: soft enough that the learner's own playing leads.
     *
     * Source: design board R3 (Piano Coach Mockup, Play along).
     */
    public const val BACKING_VELOCITY: Int = 50

    /**
     * The minutes of the session's play-along step, taken from the song's share.
     *
     * Why: about two or three passes of a short piece.
     *
     * Source: design board R1 (Piano Coach Mockup, session minutes).
     */
    public const val PLAY_ALONG_MINUTES: Int = 4

    /**
     * The qualifying reviews the retention report needs before it shows a sentence and chart.
     *
     * Why: below about 30 the overall recall share swings by more than 10 points, so the sentence would mislead.
     *
     * Source: binomial standard error at p = 0.9, n = 30 (about 5.5 points); owner decision 2026-11-28.
     */
    public const val RETENTION_MIN_REVIEWS: Int = 30

    /**
     * The reviews a retention-report bin needs for its dot to be drawn filled.
     *
     * Why: fewer makes a bin's dot little more than noise; a hollow dot says "few data".
     *
     * Source: owner decision 2026-11-28.
     */
    public const val RETENTION_MIN_BIN_REVIEWS: Int = 5

    /**
     * The edges, in percent of predicted recall, of the retention report's bins: [0,70), [70,80), [80,90), [90,95),
     * [95,101) (101 so that 100% falls in the top bin).
     *
     * Why: the scheduler aims at [DESIRED_RETENTION] 0.9, so most reviews sit near 85 to 95%: finer bins there, one
     * wide bin below.
     *
     * Source: `docs/algorithms/scheduler.md`; owner decision 2026-11-28.
     */
    public val RETENTION_BIN_EDGES_PERCENT: List<Int> = listOf(0, 70, 80, 90, 95, 101)

    /**
     * The newest runs of a passage that the Results bar heat counts.
     *
     * Why: enough runs that one bad take doesn't paint a bar, few enough that old slips the learner fixed fade within
     * a week of practice.
     *
     * Source: owner decision 2026-11-28.
     */
    public const val BAR_HEAT_RUNS: Int = 5

    /**
     * The slips per score note from which a bar counts as warm in the bar heat (level SOME).
     *
     * Why: about one slip in ten notes is the point where a bar is worth a second look; below it is everyday noise.
     *
     * Source: judgement, to revisit with dogfood data (owner, 2026-11-28).
     */
    public const val BAR_HEAT_SOME_RATE: Double = 0.1

    /**
     * The slips per score note from which a bar counts as hot in the bar heat (level MANY).
     *
     * Why: nearly one slip in three notes means the bar is not yet under the fingers and is the likely spot to loop.
     *
     * Source: judgement, to revisit with dogfood data (owner, 2026-11-28).
     */
    public const val BAR_HEAT_MANY_RATE: Double = 0.3

    /**
     * The smallest piece-score gain, in percentage points, that the Progress highlights praise.
     *
     * Why: smaller gains are within run-to-run noise and would praise luck.
     *
     * Source: owner decision 2026-11-28 (M7.4 Progress highlights).
     */
    public const val HIGHLIGHT_MIN_GAIN_POINTS: Int = 5

    /**
     * The most lines the Progress highlights card lists.
     *
     * Why: the mock's column fits three two-line items at 412 dp height.
     *
     * Source: Piano Coach Mockup, Progress week board.
     */
    public const val HIGHLIGHT_MAX_ITEMS: Int = 3

    /**
     * How many times a sync reads the remote again and merges again after another phone wrote in between, before it
     * gives up with a clash.
     *
     * Why: two phones syncing in the same seconds is rare; three rounds settle it, and more would loop on a broken
     * remote.
     *
     * Source: judgement.
     */
    public const val SYNC_MAX_CLASH_RETRIES: Int = 3

    /**
     * Minutes before WorkManager first retries a sync that couldn't finish (no network, a Drive hiccup); it doubles
     * the wait after each further failure.
     *
     * Why: a Drive hiccup usually clears in minutes, and a retry every few minutes costs a phone nothing.
     *
     * Source: judgement; WorkManager's minimum backoff is 10 seconds.
     */
    public const val SYNC_BACKOFF_MINUTES: Long = 5

    /**
     * How many concepts before the current one the compact course strip on Today shows.
     *
     * Why: one look back reminds the learner what they just finished, and the strip must stay one short row in
     * landscape under the session hero.
     *
     * Source: layout choice for the 412 dp landscape height (`docs/ui/living-studio.md`, Today); revisit with
     * learner feedback.
     */
    public const val PATH_STRIP_BEFORE: Int = 1

    /**
     * How many concepts after the current one the compact course strip shows.
     *
     * Why: one step ahead shows what comes next; three chips and the Full path button fit one row in landscape.
     *
     * Source: layout choice for the 412 dp landscape height (`docs/ui/living-studio.md`, Today); revisit with
     * learner feedback.
     */
    public const val PATH_STRIP_AFTER: Int = 1

    /**
     * How far a tap-and-hold run's key release may stray from a step's written end, either side, as a fraction of a
     * beat (a quarter note).
     *
     * Why: a beginner's release is looser than an onset and a quarter of a beat keeps a half note clearly longer than
     * a quarter.
     *
     * Source: the same reasoning as the onset band's beat fraction ([TIMING_TOLERANCE_BEAT_FRACTION]), to be checked
     * with the owner's hardware check.
     */
    public const val HOLD_RELEASE_TOLERANCE_BEAT_FRACTION: Double = 0.25

    /**
     * Lowest share (0.0-1.0) of expected onsets marked `OnTime` for a tap run to earn `Band.GOOD` (with no missed
     * onsets and at most [TAP_GOOD_MAX_EXTRAS] extra taps).
     *
     * Why: lets a learner pass with an occasional rushed or dragged tap once every written rhythm onset was hit and
     * stray taps stayed rare, without accepting loose timing.
     *
     * Source: owner spec #441 (2026-11-30), aligned near `BAND_GOOD_MIN_ACCURACY` (0.80), to tune from dogfood.
     */
    public const val TAP_GOOD_ON_TIME_FRACTION: Double = 0.85

    /**
     * Most extra taps a tap run may have and still earn `Band.GOOD` (with no missed onsets and at least
     * [TAP_GOOD_ON_TIME_FRACTION] of expected onsets on time).
     *
     * Why: a couple of accidental stray presses or rest taps should not fail an otherwise steady rhythm take, while
     * repeated extra taps show the pulse is not settled.
     *
     * Source: owner spec #441 (2026-11-30), starting value to tune from dogfood.
     */
    public const val TAP_GOOD_MAX_EXTRAS: Int = 2

    /**
     * How long, in milliseconds, the first-note check waits for a Note On from the piano the learner just chose before
     * it gives up with "No notes from <name>" (nothing is remembered).
     *
     * Why: long enough to reach the piano and press a key, short enough that a silent wrong input is caught.
     *
     * Source: owner decision 2026-11-30 (spec #386).
     */
    public const val FIRST_NOTE_CHECK_MS: Long = 20_000

    /**
     * How long, in milliseconds, the practice screen waits for its dropped piano before the "Reconnecting" banner adds
     * "Open Pianos".
     *
     * Why: a Bluetooth link usually comes back within seconds (see [BLE_RECONNECT_INITIAL_MS]); past 15 s the learner
     * likely needs to act (switch the piano on, fix the pairing).
     *
     * Source: owner decision 2026-11-30 (spec #361).
     */
    public const val RESUME_HELP_AFTER_MS: Long = 15_000

    /**
     * How long a dropped piano stays quiet (the header chip only) before the reconnect dialog opens, in milliseconds.
     *
     * Why: Android's link to some pianos drops for 1 to 3 s and comes back by itself; a dialog for those is noise.
     *
     * Source: docs/protocols/ble-midi.md "Riding out a brief drop"; owner decision 2026-12-06 (spec #539, board S4).
     */
    public const val RECONNECT_DIALOG_DELAY_MS: Long = 2_000

    /**
     * How long, in milliseconds, the practice screen waits after its piano shows Ready again before it reopens the
     * piano, and between reopen attempts that fail.
     *
     * Why: right after a drop the helper may still show the old Ready, and a link that just came back may fail the
     * first open; a short pause lets the list settle and keeps a failing reopen from spinning.
     *
     * Source: matches [BLE_RECONNECT_INITIAL_MS], the adapter's first reopen wait (spec #361 review).
     */
    public const val RESUME_RETRY_MS: Long = 1_000
}
