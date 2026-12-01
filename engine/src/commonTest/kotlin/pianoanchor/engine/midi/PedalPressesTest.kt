package pianoanchor.engine.midi

import pianoanchor.engine.Tunables
import kotlin.test.Test
import kotlin.test.assertEquals

class PedalPressesTest {
    private val down = 127
    private val up = 0

    private fun count(vararg values: Int) = PedalPresses().also { p -> values.forEach(p::onPedal) }.count

    @Test
    fun startsAtZero() = assertEquals(0, PedalPresses().count)

    @Test
    fun aFullPressCountsOne() = assertEquals(1, count(down, up))

    @Test
    fun bounceInsideTheHysteresisCountsOnce() {
        val between = Tunables.PEDAL_UP_VALUE
        assertEquals(1, count(down, between, down))
    }

    @Test
    fun threePressesCountThree() = assertEquals(3, count(down, up, down, up, down, up))

    @Test
    fun aLiftWithoutPressCountsNothing() =
        assertEquals(
            0,
            count(
                up,
                Tunables.PEDAL_UP_VALUE - 1,
                Tunables.PEDAL_DOWN_VALUE - 1,
            ),
        )

    @Test
    fun aPedalHeldDownCountsOnceWhateverTheValuesAbovePressAre() =
        assertEquals(1, count(Tunables.PEDAL_DOWN_VALUE, down, Tunables.PEDAL_DOWN_VALUE))
}
