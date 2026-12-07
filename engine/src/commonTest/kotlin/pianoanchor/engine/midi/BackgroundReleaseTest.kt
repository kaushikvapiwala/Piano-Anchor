package pianoanchor.engine.midi

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import pianoanchor.engine.Tunables
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundReleaseTest {
    private val grace = Tunables.BACKGROUND_RELEASE_GRACE_MS

    private fun TestScope.subject(log: MutableList<String>) =
        BackgroundRelease(backgroundScope, start = { log += "start" }, release = { log += "release" })

    @Test
    fun `a short trip away keeps the piano`() =
        runTest {
            val log = mutableListOf<String>()
            val r = subject(log)
            r.onForeground()
            r.onBackground()
            advanceTimeBy(grace - 1)
            r.onForeground()
            advanceTimeBy(2 * grace)
            runCurrent()
            assertEquals(listOf("start", "start"), log)
        }

    @Test
    fun `coming back as the grace period ends skips the release that was due`() =
        runTest {
            val log = mutableListOf<String>()
            val r = subject(log)
            r.onBackground()
            // Due at the same instant, after the timer: the timer has queued its release, which hasn't run yet.
            backgroundScope.launch {
                delay(grace)
                r.onForeground()
            }
            advanceTimeBy(grace)
            runCurrent()
            assertEquals(listOf("start"), log)
        }

    @Test
    fun `a system screen opened as the grace period ends skips the release that was due`() =
        runTest {
            val log = mutableListOf<String>()
            val r = subject(log)
            r.onBackground()
            backgroundScope.launch {
                delay(grace)
                r.beginExternal()
            }
            advanceTimeBy(grace)
            runCurrent()
            assertEquals(emptyList(), log)
        }

    @Test
    fun `a screen that never returned does not hold the piano after the app comes back`() =
        runTest {
            val log = mutableListOf<String>()
            val r = subject(log)
            r.beginExternal()
            r.onBackground()
            r.onForeground() // the picker's task went away; no result will come
            r.onBackground()
            advanceTimeBy(grace + 1)
            runCurrent()
            assertEquals(listOf("start", "release"), log)
        }

    @Test
    fun `staying away past the grace period releases once`() =
        runTest {
            val log = mutableListOf<String>()
            val r = subject(log)
            r.onForeground()
            r.onBackground()
            advanceTimeBy(grace + 1)
            runCurrent()
            assertEquals(listOf("start", "release"), log)
            r.onForeground()
            runCurrent()
            assertEquals(listOf("start", "release", "start"), log)
        }

    @Test
    fun `an app-owned picker holds the piano however long it is open`() =
        runTest {
            val log = mutableListOf<String>()
            val r = subject(log)
            r.onForeground()
            r.beginExternal()
            r.onBackground()
            advanceTimeBy(10 * grace)
            assertEquals(listOf("start"), log)
            r.endExternal()
            r.onForeground()
            runCurrent()
            assertEquals(listOf("start", "start"), log)
        }

    @Test
    fun `a picker that ends while still away starts the grace period`() =
        runTest {
            val log = mutableListOf<String>()
            val r = subject(log)
            r.onForeground()
            r.beginExternal()
            r.onBackground()
            r.endExternal()
            advanceTimeBy(grace + 1)
            runCurrent()
            assertEquals(listOf("start", "release"), log)
        }

    @Test
    fun `nested system screens count`() =
        runTest {
            val log = mutableListOf<String>()
            val r = subject(log)
            r.onForeground()
            r.beginExternal()
            r.beginExternal()
            r.onBackground()
            r.endExternal()
            advanceTimeBy(10 * grace)
            runCurrent()
            assertEquals(listOf("start"), log)
        }

    @Test
    fun `an unmatched end does not hold the piano later`() =
        runTest {
            val log = mutableListOf<String>()
            val r = subject(log)
            r.endExternal()
            r.onBackground()
            advanceTimeBy(grace + 1)
            runCurrent()
            assertEquals(listOf("release"), log)
        }

    @Test
    fun `coming back during a running release starts again after it`() =
        runTest {
            val log = mutableListOf<String>()
            val gate = CompletableDeferred<Unit>()
            val r =
                BackgroundRelease(
                    backgroundScope,
                    start = { log += "start" },
                    release = {
                        log += "release"
                        gate.await()
                        log += "released"
                    },
                )
            r.onForeground()
            r.onBackground()
            advanceTimeBy(grace + 1)
            runCurrent()
            r.onForeground()
            runCurrent()
            assertEquals(listOf("start", "release"), log)
            gate.complete(Unit)
            runCurrent()
            assertEquals(listOf("start", "release", "released", "start"), log)
        }
}
