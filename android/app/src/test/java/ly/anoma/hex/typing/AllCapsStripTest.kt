package ly.anoma.hex.typing

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A word typed in ALL CAPS (caps lock, emphasis): space leaves it, the strip still offers the taps' readings in capitals. */
class AllCapsStripTest {
    private val grid = KeyGrid(buildMap {
        for ((row, letters) in listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").withIndex())
            for ((i, c) in letters.withIndex()) put(c, KeyPoint(201 + (i - (letters.length - 1) / 2.0) * 39.5, 66.5 + 56 * row))
    }, 39.5, 56.0)
    private fun typed(letters: String) = TypingWord(SpatialDecoder(TypingModel.file(File("src/main/assets/typing/en.hextm"), "en")), true).apply {
        for (c in letters) grid.centres.getValue(c.lowercaseChar()).let { letter(c.toString(), it.x, it.y, this@AllCapsStripTest.grid) }
    }

    @Test fun aMisspeltCapsWordOffersItsReadingButSpaceLeavesIt() {
        val w = typed("SOMSONE")
        assertNull("space corrects no ALL CAPS word", w.replacement())
        val strip = w.strip()
        assertEquals(strip.toString(), Suggestion.Kind.Typed, strip.first().kind)
        assertTrue(strip.toString(), strip.none { it.kind == Suggestion.Kind.Fix })
        assertTrue(strip.toString(), "SOMEONE" in strip.map { it.text })
    }

    @Test fun shorthandInCapitalsOffersNoReadings() {
        val strip = typed("APU").strip()
        assertTrue(strip.toString(), strip.none { it.kind == Suggestion.Kind.Fix })
        val api = typed("API").strip().map { it.text }
        assertTrue(api.toString(), api.all { it.startsWith("API") })
    }
}
