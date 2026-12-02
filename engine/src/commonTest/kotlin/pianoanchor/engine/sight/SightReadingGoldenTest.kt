package pianoanchor.engine.sight

import kotlin.test.Test
import kotlin.test.assertEquals

private val GOLDEN_HASHES =
    mapOf(
        7L to
            listOf(
                -1534046474,
                1514319972,
                1128587755,
                -1553198440,
                -715284265,
                -2113299345,
                1065938168,
                346822162,
                -753464577,
                841197426,
                -695792026,
                -1912152160,
                -1912152160,
                -1860395416,
                377728879,
                -1828894569,
                -1955425902,
                -1327750676,
                -1443921513,
                708470659,
                -433575347,
                -1334706920,
                -825347454,
            ),
        99L to
            listOf(
                -1065309856,
                -1602450795,
                -1186172546,
                283607104,
                807739988,
                1417474602,
                -1993214285,
                -132679356,
                -1827685132,
                -2066263256,
                -526209754,
                -2146549036,
                -2146549036,
                1680474331,
                492106478,
                1611391879,
                -425395076,
                -1210553842,
                442217314,
                1835622323,
                -1059018885,
                1349159387,
                -266307312,
            ),
    )

class SightReadingGoldenTest {
    @Test
    fun `levels 1 to 23 are unchanged for a seed`() {
        GOLDEN_HASHES.forEach { (seed, hashes) ->
            val actual =
                (1..hashes.size).map { level ->
                    SightReadingGenerator
                        .passage(level, seed)
                        .steps
                        .joinToString(",") { step ->
                            "${step.onsetTicks}:" +
                                step.notes
                                    .map { "${it.pitch.number}/${it.lengthTicks}" }
                                    .sorted()
                                    .joinToString("+")
                        }.hashCode()
                }
            assertEquals(hashes, actual, "seed $seed changed")
        }
    }
}
