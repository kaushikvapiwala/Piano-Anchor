package pianoanchor.engine.matcher

import kotlin.test.Test
import kotlin.test.assertEquals

class CountInTest {
    @Test
    fun twoBarsBelowSixtyBpm() {
        assertEquals(2, countInBars(59))
        assertEquals(2, countInBars(40))
    }

    @Test
    fun oneBarFromSixtyBpm() {
        assertEquals(1, countInBars(60))
        assertEquals(1, countInBars(120))
    }
}
