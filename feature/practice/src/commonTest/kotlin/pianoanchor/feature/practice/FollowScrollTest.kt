package pianoanchor.feature.practice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FollowScrollTest {
    private val viewport = 400f
    private val margin = 60f

    @Test
    fun aKeyInsideTheViewNeedsNoScroll() {
        assertNull(followScroll(listOf(100f..150f), 0f, viewport, margin))
    }

    @Test
    fun noWaitingKeysNeedNoScroll() {
        assertNull(followScroll(emptyList(), 0f, viewport, margin))
    }

    @Test
    fun aKeyPastTheRightEdgeScrollsItsRightEdgePlusMarginToTheViewportEdge() {
        assertEquals(210f, followScroll(listOf(500f..550f), 0f, viewport, margin))
    }

    @Test
    fun aKeyBeforeTheLeftEdgeScrollsBackToTheMargin() {
        assertEquals(140f, followScroll(listOf(200f..250f), 300f, viewport, margin))
    }

    @Test
    fun aChordWiderThanTheViewPutsItsLowestKeyAtTheLeftMargin() {
        assertEquals(40f, followScroll(listOf(100f..150f, 600f..650f), 0f, viewport, margin))
    }

    @Test
    fun aWideChordAlreadyAlignedStaysPut() {
        assertNull(followScroll(listOf(100f..150f, 600f..650f), 40f, viewport, margin))
    }
}
