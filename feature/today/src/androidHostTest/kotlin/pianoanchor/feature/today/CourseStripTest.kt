package pianoanchor.feature.today

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.lesson.CourseMarks
import pianoanchor.engine.lesson.CoursePath
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.session.Card
import pianoanchor.engine.session.Session
import pianoanchor.engine.session.SessionRunner
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals

/** The compact course strip under the hero: its words, TalkBack text, full path and routes. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [COURSE_TEST_SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class CourseStripTest {
    private val course = CourseProgress.skills(Curriculum)
    private val session = Session(listOf(Card.Ear(listOf(Skills.MIDDLE_C), 3)), 0, 5, 6, 3, emptyList())

    private fun path(
        passed: Int,
        learned: Int = 0,
        due: Set<String> = emptySet(),
        inProgress: Set<String> = emptySet(),
    ) = CoursePath.build(
        Curriculum,
        CourseMarks(
            course.take(passed).mapTo(LinkedHashSet()) { it.id },
            course.take(learned).mapTo(LinkedHashSet()) { it.id },
            course.getOrNull(passed),
        ),
        due,
        inProgress,
    )

    private fun state(path: List<pianoanchor.engine.lesson.PathUnit>?) =
        TodayState(session = session, steps = SessionRunner.steps(session), path = path)

    @Test
    fun aNewLearnerSeesUnitZeroWithTheFirstConceptNext() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { TodayScreen(state(path(0)), TodayActions()) } }

            onNodeWithText("Unit 0 · ${Curriculum.units.first().title}").assertIsDisplayed()
            onNodeWithContentDescription("Unit 0, ${course[0].title}, Next").assertExists()
            onNodeWithContentDescription("Unit 0, ${course[1].title}, Not started").assertExists()
            onNodeWithText("Full path").assertIsDisplayed()
        }

    @Test
    fun aMidCourseLearnerSeesEveryStateInWordsAndAReviewApartFromThePlace() =
        runComposeUiTest {
            val progress = path(passed = 3, learned = 1, due = setOf(course[0].id), inProgress = setOf(course[3].id))
            setContent { PianoAnchorTheme { TodayScreen(state(progress), TodayActions()) } }

            onNodeWithText("Full path").performClick()

            onAllNodesWithContentDescription("Unit 0, ${course[0].title}, Learned, review due").onFirst().assertExists()
            onAllNodesWithContentDescription("Unit 0, ${course[1].title}, Practised").onFirst().assertExists()
            onAllNodesWithContentDescription("Unit 0, ${course[3].title}, In progress").onFirst().assertExists()
            onAllNodesWithContentDescription("Unit 0, ${course[4].title}, Not started").onFirst().assertExists()
            onAllNodesWithText("Learned · Review due", useUnmergedTree = true).assertCountEquals(1)
        }

    @Test
    fun aFinishedCourseSaysCompleteAndStillOffersTheFullPath() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { TodayScreen(state(path(course.size, course.size)), TodayActions()) } }

            onNodeWithText("Course complete").assertIsDisplayed()
            onNodeWithText("Full path").assertIsDisplayed()
        }

    @Test
    fun noPathLeavesTheTodayShellAlone() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { TodayScreen(state(null), TodayActions()) } }

            onNodeWithText("Full path").assertDoesNotExist()
            onNodeWithText("Start session").assertIsDisplayed()
        }

    @Test
    fun theFullPathOpensAtTheCurrentConceptAndBacktrackingBringsItBack() =
        runComposeUiTest {
            val current = course.size - 2
            setContent { PianoAnchorTheme { TodayScreen(state(path(current)), TodayActions()) } }
            val unit = Curriculum.units.indexOfFirst { course[current].id in it.skills }
            val row = "Unit $unit, ${course[current].title}, Next"

            onNodeWithText("Full path").performClick()
            onAllNodesWithContentDescription(row).onLast().assertIsDisplayed()

            onNodeWithText("Hide full path").performScrollTo()
            onAllNodesWithContentDescription("Unit 0, ${course[0].title}, Practised").onLast().performScrollTo()
            onNodeWithText("Back to current concept").performScrollTo().performClick()

            onAllNodesWithContentDescription(row).onLast().assertIsDisplayed()
            onNodeWithText("Hide full path").performScrollTo().performClick()
            onNodeWithText("Full path").performScrollTo().assertIsDisplayed()
        }

    @Test
    fun aSavedLessonStepSaysInProgressEvenOnAPassedConcept() =
        runComposeUiTest {
            val progress = path(passed = 2, learned = 1, inProgress = setOf(course[0].id, course[1].id))
            setContent { PianoAnchorTheme { TodayScreen(state(progress), TodayActions()) } }

            onNodeWithText("Full path").performClick()

            onAllNodesWithContentDescription("Unit 0, ${course[0].title}, In progress").onFirst().assertExists()
            onAllNodesWithContentDescription("Unit 0, ${course[1].title}, In progress").onFirst().assertExists()
        }

    @Test
    fun aConceptOpensItsLessonAndMoreSongsOpensSongs() =
        runComposeUiTest {
            val opened = mutableListOf<String>()
            var songs = 0
            setContent {
                PianoAnchorTheme {
                    TodayScreen(
                        state(path(0)),
                        TodayActions(onOpenLesson = { opened += it }, onSongs = { songs++ }),
                    )
                }
            }

            onNodeWithContentDescription("Unit 0, ${course[1].title}, Not started").performClick()
            onNodeWithText("Full path").performClick()
            onNodeWithText("More songs").performScrollTo().performClick()

            assertEquals(listOf(course[1].id), opened)
            assertEquals(1, songs)
        }

    @Test
    fun startStillStartsTheSessionWithTheStripShown() =
        runComposeUiTest {
            val starts = mutableListOf<Set<Int>>()
            setContent {
                PianoAnchorTheme { TodayScreen(state(path(1)), TodayActions(onStartSession = { starts += it })) }
            }

            onNodeWithText("Start session").performClick()

            assertEquals(listOf<Set<Int>>(emptySet()), starts)
        }

    @Test
    fun atDoubleFontScaleTheStripScrollsIntoView() =
        runComposeUiTest {
            setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, fontScale = COURSE_FONT_SCALE),
                ) {
                    PianoAnchorTheme { TodayScreen(state(path(2)), TodayActions()) }
                }
            }

            onNodeWithText("Full path").performScrollTo().assertIsDisplayed()
        }
}

private const val COURSE_TEST_SDK = 36
private const val COURSE_FONT_SCALE = 2f
