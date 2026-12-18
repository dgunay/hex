package ly.anoma.hex.typing

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Labs › Keyboard › Number row slips: a number-row digit typed with letters is read as a slip for the letter under it. */
class DigitSlipsTest {
    private val model = TypingModel.file(File("src/main/assets/typing/en.hextm"), "en")
    private val top = "qwertyuiop"
    private val grid = KeyGrid(buildMap {
        for ((row, letters) in listOf(top, "asdfghjkl", "zxcvbnm").withIndex())
            for ((i, c) in letters.withIndex()) put(c, KeyPoint(201 + (i - (letters.length - 1) / 2.0) * 39.5, 66.5 + 56 * row))
    }, 39.5, 56.0)
    private val digits = "1234567890"

    // A digit at the middle of its key, a number row (48 px, as the phone's) above the letter under it.
    private fun point(c: Char) = if (c in digits) grid.centres.getValue(top[digits.indexOf(c)]).let { KeyPoint(it.x, it.y - 48) }
        else grid.centres.getValue(c)

    private fun decide(typed: String, on: Boolean = true) = SpatialDecoder(model).also { it.digitSlips = on }.let { d ->
        d.decide(typed, typed.map { c -> point(c).let { d.score(grid, it.x, it.y) } }, -1, false).replace
    }

    @Test fun aDigitForTheLetterUnderItIsCorrected() {
        assertEquals("yet", decide("6et"))
        assertEquals("the", decide("th3"))
        assertEquals("you", decide("y9u"))
        assertEquals("in", decide("8n"))
        assertEquals("on", decide("9n"))
    }

    @Test fun offReadsNothingWithADigitInIt() {
        assertNull(decide("6et", on = false))
    }

    @Test fun wordsWithDigitsStay() {
        val changed = listOf("mp3", "2nd", "1st", "4k", "b2b", "6pm", "3d", "i18n", "covid19", "2026", "531")
            .mapNotNull { typed -> decide(typed)?.let { "$typed→$it" } }
        assertEquals(emptyList<String>(), changed)
    }
}
