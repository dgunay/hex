package ly.anoma.hex.typing

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** Settings › Keyboard › Stronger autocorrect, without Labs › Keyboard › Neural autocorrect's model. */
class StrongerAutocorrectTest {
    private val model = TypingModel.file(File("src/main/assets/typing/en.hextm"), "en")
    private val grid = KeyGrid(buildMap {
        for ((row, letters) in listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").withIndex())
            for ((i, c) in letters.withIndex()) put(c, KeyPoint(201 + (i - (letters.length - 1) / 2.0) * 39.5, 66.5 + 56 * row))
    }, 39.5, 56.0)

    private fun decide(typed: String, strong: Boolean) = SpatialDecoder(model).also { it.strong = strong }.let { d ->
        d.decide(typed, typed.map { c -> grid.centres.getValue(c).let { d.score(grid, it.x, it.y) } }, -1, false).replace
    }

    @Test fun aLetterForTheSpaceStillReadsAsTheSpace() {
        for ((typed, meant) in listOf("tonfind" to "to find", "itnwas" to "it was", "tobsee" to "to see", "inbthe" to "in the")) {
            assertEquals("without Stronger autocorrect", meant, decide(typed, false))
            assertEquals("with it, not \"ton find\" or \"fitness\"", meant, decide(typed, true))
        }
    }

    @Test fun twoSlipsInALongWord() {
        assertEquals("keyboard", decide("kehbaodd", true))
    }

    // A phone's keys in its own pixels (centres measured from a typing log), and taps from it that read "sodtrware" for
    // "software": f's tap on d and a stray r, with the o and the first r off their rows. The beam lost "sof…" early and
    // nothing at all was offered.
    @Test fun twoSlipsWithLooseTapsStillRead() {
        val centres = mapOf(
            'q' to (67 to 242), 'w' to (174 to 242), 'e' to (277 to 234), 'r' to (381 to 242), 't' to (468 to 240), 'y' to (612 to 246), 'u' to (701 to 239), 'i' to (812 to 239), 'o' to (917 to 241), 'p' to (1013 to 244),
            'a' to (108 to 365), 's' to (216 to 370), 'd' to (329 to 379), 'f' to (427 to 364), 'g' to (528 to 359), 'h' to (659 to 381), 'j' to (759 to 367), 'k' to (855 to 359), 'l' to (975 to 370),
            'z' to (222 to 509), 'x' to (329 to 509), 'c' to (436 to 509), 'v' to (532 to 504), 'b' to (654 to 498), 'n' to (760 to 491), 'm' to (867 to 495),
        )
        val phone = KeyGrid(centres.mapValues { (_, p) -> KeyPoint(p.first.toDouble(), p.second.toDouble()) }, 107.0, 133.0)
        val taps = listOf(202 to 383, 889 to 279, 301 to 406, 480 to 289, 358 to 169, 174 to 228, 107 to 353, 370 to 245, 277 to 213)
        val d = SpatialDecoder(model).also { it.strong = true }
        assertEquals("software", d.decide("sodtrware", taps.map { (x, y) -> d.score(phone, x.toDouble(), y.toDouble()) }, -1, false).replace)
    }
}
