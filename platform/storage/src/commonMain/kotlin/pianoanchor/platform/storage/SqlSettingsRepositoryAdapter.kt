@file:Suppress("TooManyFunctions") // The stored text of each setting has its own small reader or writer.

package pianoanchor.platform.storage

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.LessonStep
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.NoteNames
import pianoanchor.core.model.Release
import pianoanchor.core.model.Settings
import pianoanchor.core.model.Strictness
import pianoanchor.core.model.WEEKLY_GOAL_DAYS_RANGE
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.platform.storage.db.PianoAnchorDatabase
import pianoanchor.platform.storage.db.SettingsQueries
import kotlin.time.Clock
import kotlin.time.Instant

private const val DAILY_BUDGET = "daily_budget"
private const val WEEKLY_GOAL_DAYS = "weekly_goal_days"
private const val CLICK_ON = "click_on"
private const val UPDATE_CHECK_ON = "update_check_on"
private const val ONBOARDED = "onboarded"
private const val LAST_UPDATE_CHECK = "last_update_check"
private const val LATEST_RELEASE = "latest_release"
private const val DISMISSED_UPDATE = "dismissed_update"
private const val STRICTNESS = "strictness"
private const val START_KEY = "start_key"
private const val LAST_PIANO = "last_piano"
private const val FORGOTTEN_PIANOS = "forgotten_pianos"
private const val FORGOTTEN_PIANOS_SEPARATOR = "|"
private const val LESSON_STEPS = "lesson_steps"
private const val PEDAL_CONTROL_ON = "pedal_control_on"
private const val NOTE_NAMES = "note_names"
private const val PAUSED_WEEKS = "paused_weeks"
private const val SESSION_DAY = "session_day"
private const val SESSION_FINISHED = "session_finished"
private const val SESSION_COMPLETED = "session_completed"
private const val FIRST_SYNC_DONE = "first_sync_done"

/** A stored text that is "not set" (the rows of absent values hold it, so every update writes every row). */
private const val UNSET = ""

/** Separates a piano's id from its name in the `last_piano` row; an id (`ble:<ADDRESS>`) has no line break. */
private const val PIANO_SEPARATOR = "\n"

/** Separates the `skill=STEP` entries of the `lesson_steps` row and a skill's id from its step. */
private const val LESSON_ENTRY_SEPARATOR = "\n"
private const val LESSON_STEP_SEPARATOR = "="

/** Separates the dates of the `paused_weeks` row. */
private const val PAUSED_WEEK_SEPARATOR = ","

/** Separates the step keys of the `session_finished` row; a key (`kind:passage-id`) has no line break. */
private const val SESSION_KEY_SEPARATOR = "\n"

/** Separates a release's version from its page URL in the `latest_release` row; neither contains a space. */
private const val RELEASE_SEPARATOR = " "

/**
 * [SettingsRepositoryPort] in the on-device SQLite database, one text row per setting. The per-phone ones (the update
 * check, the last piano, whether the first sync happened) are stored for the phone, the others for the active learner
 * (`profile.active`), whose switch re-emits [settings]. A missing row reads as the default, and so does a
 * value that can't be read (it is overwritten by the next [update], which writes every row).
 * [driver] comes from `createPianoAnchorDatabaseDriver`; every query runs on [dispatcher] (`Dispatchers.IO` in the
 * app). Each per-learner row keeps the time its value last changed ([now] at that update), which sync compares between
 * phones; an update that leaves a value as it was leaves its time alone.
 */
public class SqlSettingsRepositoryAdapter(
    driver: SqlDriver,
    private val dispatcher: CoroutineDispatcher,
    private val now: () -> Instant = { Clock.System.now() },
) : SettingsRepositoryPort {
    private val queries = PianoAnchorDatabase(driver).settingsQueries

    /** Serialises updates, so concurrent ones each see the result of the one before. */
    private val updates = Mutex()

    // Re-runs after every write to `setting`.
    override val settings: Flow<Settings> =
        queries
            .selectAll()
            .asFlow()
            .map { withContext(dispatcher) { queries.read() } }
            .storage("settings")

    override suspend fun update(change: (Settings) -> Settings) {
        updates.withLock {
            withContext(dispatcher) {
                storage("update") {
                    queries.transaction {
                        val updated = change(queries.read())
                        val nowMs = now().toEpochMilliseconds()
                        updated.learnerRows().forEach { (key, text) ->
                            // A new row that holds the default is as old as having no row; any other is new.
                            queries.putLearner(key, text, if (text == DEFAULT_ROWS[key]) 0L else nowMs, nowMs)
                        }
                        queries.putDevice(UPDATE_CHECK_ON, updated.updateCheckOn.toString())
                        queries.putDevice(LAST_UPDATE_CHECK, updated.lastUpdateCheck.stored())
                        queries.putDevice(LATEST_RELEASE, updated.latestRelease.stored())
                        queries.putDevice(DISMISSED_UPDATE, updated.dismissedUpdate ?: UNSET)
                        queries.putDevice(LAST_PIANO, updated.lastPiano.stored())
                        queries.putDevice(START_KEY, updated.startKey.stored())
                        queries.putDevice(
                            FORGOTTEN_PIANOS,
                            updated.forgottenPianos.sorted().joinToString(FORGOTTEN_PIANOS_SEPARATOR),
                        )
                        queries.putDevice(FIRST_SYNC_DONE, updated.firstSyncDone.toString())
                    }
                }
            }
        }
    }
}

/** The per-learner rows of [this] as (key, text) pairs: every setting that is stored for the learner, not the phone. */
private fun Settings.learnerRows(): List<Pair<String, String>> =
    listOf(
        DAILY_BUDGET to dailyBudget.name,
        WEEKLY_GOAL_DAYS to weeklyGoalDays.toString(),
        CLICK_ON to clickOn.toString(),
        ONBOARDED to onboarded.toString(),
        STRICTNESS to strictness.name,
        LESSON_STEPS to lessonSteps.stored(),
        PEDAL_CONTROL_ON to pedalControlOn.toString(),
        NOTE_NAMES to noteNames.name,
        PAUSED_WEEKS to pausedWeeks.sorted().joinToString(PAUSED_WEEK_SEPARATOR),
        SESSION_DAY to sessionDay.stored(),
        SESSION_FINISHED to sessionFinished.sorted().joinToString(SESSION_KEY_SEPARATOR),
        SESSION_COMPLETED to sessionCompleted.toString(),
    )

/** The text of each per-learner row of the default settings. */
private val DEFAULT_ROWS: Map<String, String> = Settings().learnerRows().toMap()

/** The stored settings, read at once. */
private fun SettingsQueries.read(): Settings =
    selectAll().executeAsList().associate { it.key to it.text_value }.toSettings()

/** The settings these stored values (by key) hold; each missing or unreadable one is the default. */
private fun Map<String, String>.toSettings(): Settings {
    val defaults = Settings()
    return Settings(
        dailyBudget =
            read(DAILY_BUDGET, defaults.dailyBudget) { name -> DailyBudget.entries.firstOrNull { it.name == name } },
        weeklyGoalDays =
            read(WEEKLY_GOAL_DAYS, defaults.weeklyGoalDays) { text ->
                WEEKLY_GOAL_DAYS_RANGE.firstOrNull { it.toString() == text }
            },
        clickOn = read(CLICK_ON, defaults.clickOn, String::toBooleanStrictOrNull),
        updateCheckOn = read(UPDATE_CHECK_ON, defaults.updateCheckOn, String::toBooleanStrictOrNull),
        onboarded = read(ONBOARDED, defaults.onboarded, String::toBooleanStrictOrNull),
        lastUpdateCheck = this[LAST_UPDATE_CHECK]?.toLocalDateOrNull(),
        latestRelease = this[LATEST_RELEASE]?.toReleaseOrNull(),
        dismissedUpdate = this[DISMISSED_UPDATE]?.takeIf { it != UNSET },
        strictness =
            read(
                STRICTNESS,
                defaults.strictness,
            ) { name -> Strictness.entries.firstOrNull { it.name == name } },
        lastPiano = this[LAST_PIANO]?.toPianoOrNull(),
        startKey = this[START_KEY]?.toStartKeyOrNull(),
        forgottenPianos =
            this[FORGOTTEN_PIANOS].orEmpty().split(FORGOTTEN_PIANOS_SEPARATOR).filterTo(HashSet()) {
                it.isNotBlank()
            },
        lessonSteps = this[LESSON_STEPS]?.toLessonSteps().orEmpty(),
        pedalControlOn = read(PEDAL_CONTROL_ON, defaults.pedalControlOn, String::toBooleanStrictOrNull),
        noteNames = read(NOTE_NAMES, defaults.noteNames) { name -> NoteNames.entries.firstOrNull { it.name == name } },
        pausedWeeks =
            this[PAUSED_WEEKS]
                .orEmpty()
                .split(
                    PAUSED_WEEK_SEPARATOR,
                ).mapNotNullTo(HashSet()) { it.toLocalDateOrNull() },
        sessionDay = this[SESSION_DAY]?.toLocalDateOrNull(),
        sessionFinished =
            this[SESSION_FINISHED]
                .orEmpty()
                .split(
                    SESSION_KEY_SEPARATOR,
                ).filterTo(HashSet()) { it.isNotBlank() },
        sessionCompleted = read(SESSION_COMPLETED, defaults.sessionCompleted, String::toBooleanStrictOrNull),
        firstSyncDone = read(FIRST_SYNC_DONE, defaults.firstSyncDone, String::toBooleanStrictOrNull),
    )
}

private fun Int?.stored(): String = if (this == null) UNSET else toString()

private fun String.toStartKeyOrNull(): Int? {
    val note = toIntOrNull() ?: return null
    return note.takeIf { it in MidiNote.RANGE }
}

private fun LocalDate?.stored(): String = if (this == null) UNSET else toString()

private fun Release?.stored(): String = if (this == null) UNSET else version + RELEASE_SEPARATOR + pageUrl

private fun MidiDevice?.stored(): String = if (this == null) UNSET else id + PIANO_SEPARATOR + name

private fun Map<String, LessonStep>.stored(): String =
    entries.joinToString(LESSON_ENTRY_SEPARATOR) { (id, step) -> id + LESSON_STEP_SEPARATOR + step.name }

/** The `skill=STEP` entries that can be read; a malformed one is left out. */
private fun String.toLessonSteps(): Map<String, LessonStep> =
    split(LESSON_ENTRY_SEPARATOR)
        .mapNotNull { entry ->
            val parts = entry.split(LESSON_STEP_SEPARATOR)
            val step = parts.getOrNull(1)?.let { name -> LessonStep.entries.firstOrNull { it.name == name } }
            if (parts.size == 2 && parts[0].isNotBlank() && step != null) parts[0] to step else null
        }.toMap()

private fun String.toPianoOrNull(): MidiDevice? {
    val parts = split(PIANO_SEPARATOR, limit = 2)
    return if (parts.size == 2 && parts.none { it.isBlank() }) MidiDevice(parts[0], parts[1]) else null
}

private fun String.toReleaseOrNull(): Release? {
    val parts = split(RELEASE_SEPARATOR)
    return if (parts.size == 2 && parts.none { it.isEmpty() }) Release(parts[0], parts[1]) else null
}

private fun String.toLocalDateOrNull(): LocalDate? = LocalDate.Formats.ISO.parseOrNull(this)

/** The value stored under [key] as [parse] reads it, or [default] if there is none or it is unreadable. */
private fun <T : Any> Map<String, String>.read(
    key: String,
    default: T,
    parse: (String) -> T?,
): T = this[key]?.let(parse) ?: default
