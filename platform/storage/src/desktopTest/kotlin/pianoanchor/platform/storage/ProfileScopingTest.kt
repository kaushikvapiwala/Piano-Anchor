package pianoanchor.platform.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.MemoryState
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.Rating
import pianoanchor.core.model.Review
import pianoanchor.core.model.Settings
import pianoanchor.core.model.SkillState
import pianoanchor.core.model.StorageUnavailableException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

private val DAY = LocalDate(2026, 11, 1)
private val AT = Instant.fromEpochMilliseconds(1_234)

private fun attempt(id: String) =
    Attempt(
        id = id,
        passageId = "c-d-e",
        deviceId = "usb-1",
        startedAt = AT,
        durationNanos = 5_000,
        stepCount = 3,
        wrongNotes = 0,
        incompleteChords = 0,
        accuracy = 1.0,
        band = Band.CLEAN,
        events = emptyList(),
        tempoBpm = null,
        playedNotes = emptyList(),
    )

private fun state(
    skillId: String,
    stability: Double,
) = SkillState(skillId, MemoryState(stability, 6.25), DAY, DAY, LocalDate(2026, 11, 4), 1, 2, 1, false)

/** Two learners on one database: the stores read and write only the active one's rows. */
class ProfileScopingTest {
    private val drivers = InMemoryDrivers()
    private val driver = drivers.openEmpty()
    private var ids = 0
    private val profiles =
        SqlProfileRepositoryAdapter(driver, Dispatchers.Unconfined, { AT }, { "profile-${ids++}" })
    private val attempts = SqlAttemptRepositoryAdapter(driver, Dispatchers.Unconfined)
    private val learner = SqlLearnerRepositoryAdapter(driver, Dispatchers.Unconfined)
    private val settings = SqlSettingsRepositoryAdapter(driver, Dispatchers.Unconfined)

    @AfterTest
    fun closeDrivers() = drivers.close()

    private suspend fun twoLearners(): Pair<String, String> {
        val ann = profiles.create("Ann").id
        val ben = profiles.create("Ben").id
        return ann to ben
    }

    @Test
    fun attemptQueriesSeeOnlyTheActiveProfile() =
        runTest {
            val (ann, ben) = twoLearners()
            attempts.save(attempt("a-ann"))
            profiles.setActive(ben)
            assertNull(attempts.get("a-ann"))
            assertEquals(emptySet(), attempts.passagesWithFullRun())
            assertEquals(emptyList(), attempts.summariesWithPassagePrefix("c"))
            assertNull(attempts.lastPlayed("c-d-e"))
            assertEquals(emptyMap(), attempts.minutesByDay(DAY, TimeZone.UTC))

            attempts.save(attempt("a-ben"))
            assertEquals(listOf("a-ben"), attempts.summariesWithPassagePrefix("c").map { it.id })

            profiles.setActive(ann)
            assertNotNull(attempts.get("a-ann"))
            assertNull(attempts.get("a-ben"))
            assertEquals(listOf("a-ann"), attempts.summariesWithPassagePrefix("c").map { it.id })
            assertEquals(AT, attempts.lastPlayed("c-d-e"))
        }

    @Test
    fun reviewAndStateQueriesSeeOnlyTheActiveProfile() =
        runTest {
            val (ann, ben) = twoLearners()
            // The same skill and day for both learners: the key includes the profile.
            val review = Review("pitch:c4", DAY, Rating.GOOD, "a-1", unaided = true)
            learner.record(review, state("pitch:c4", 3.5))
            profiles.setActive(ben)
            assertEquals(emptyList(), learner.reviews("pitch:c4"))
            assertEquals(emptyMap(), learner.states())
            learner.record(review.copy(rating = Rating.HARD), state("pitch:c4", 9.0))
            learner.record(review.copy(skillId = "pitch:d4"), state("pitch:d4", 1.0))
            assertEquals(Rating.HARD, learner.reviews("pitch:c4").single().rating)

            // Replacing Ben's states leaves Ann's alone.
            learner.replaceStates(listOf(state("pitch:e4", 2.0)))
            assertEquals(setOf("pitch:e4"), learner.states().keys)

            profiles.setActive(ann)
            assertEquals(Rating.GOOD, learner.reviews("pitch:c4").single().rating)
            assertEquals(setOf("pitch:c4"), learner.states().keys)
            assertEquals(
                3.5,
                learner
                    .states()
                    .getValue("pitch:c4")
                    .memory.stability,
            )
        }

    @Test
    fun instrumentsAndCalibrationShared() =
        runTest {
            val (_, ben) = twoLearners()
            val instruments = SqlInstrumentRepositoryAdapter(driver, Dispatchers.Unconfined)
            val calibration = SqlCalibrationRepositoryAdapter(driver, Dispatchers.Unconfined)
            val piano = Instrument("usb-1", "Piano", identity = null, firstSeen = AT, lastSeen = AT)
            instruments.upsert(piano)
            calibration.setLatencyOffsetNanos("usb-1", 38_000_000)

            profiles.setActive(ben)

            assertEquals(piano, instruments.get("usb-1"))
            assertEquals(38_000_000L, calibration.latencyOffsetNanos("usb-1"))
        }

    @Test
    fun practiceSettingsBelongToTheLearnerAndPhoneSettingsAreShared() =
        runTest {
            val (ann, ben) = twoLearners()
            val piano = MidiDevice("usb-1", "Piano")
            settings.update {
                it.copy(dailyBudget = DailyBudget.MIN_30, onboarded = true, updateCheckOn = false, lastPiano = piano)
            }

            profiles.setActive(ben)
            assertEquals(Settings(updateCheckOn = false, lastPiano = piano), settings.settings.first())
            settings.update { it.copy(dailyBudget = DailyBudget.MIN_15, dismissedUpdate = "v2") }

            profiles.setActive(ann)
            val annSettings = settings.settings.first()
            assertEquals(DailyBudget.MIN_30, annSettings.dailyBudget)
            assertEquals(true, annSettings.onboarded)
            assertEquals("v2", annSettings.dismissedUpdate)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun switchingTheActiveProfileReEmitsTheSettings() =
        runTest(UnconfinedTestDispatcher()) {
            val (_, ben) = twoLearners()
            settings.update { it.copy(dailyBudget = DailyBudget.MIN_30) }
            val seen = mutableListOf<Settings>()
            val job = launch { settings.settings.toList(seen) }

            profiles.setActive(ben)

            assertEquals(listOf(DailyBudget.MIN_30, DailyBudget.MIN_20), seen.map { it.dailyBudget })
            job.cancel()
        }

    @Test
    fun learnerWritesFailBeforeTheFirstProfileExists() =
        runTest {
            assertFailsWith<StorageUnavailableException> { attempts.save(attempt("a-1")) }
            assertFailsWith<StorageUnavailableException> { settings.update { it.copy(onboarded = true) } }
            assertEquals(Settings(), settings.settings.first())
        }
}
