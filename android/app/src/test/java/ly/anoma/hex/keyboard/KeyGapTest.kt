package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyGapTest {
    private fun moved(row: String, starts: List<Float>, width: Float, cells: Float = 10f) =
        row.filterIndexed { i, _ -> KeyGap.shifts(starts[i], width, cells) }

    @Test fun qwertyPartsWhereGboardSplitsIt() {
        // Row 1 fills the ten cells, row 2 is centred, row 3's letters sit between shift and delete (1.5 cells each).
        assertEquals("yuiop", moved("qwertyuiop", List(10) { it.toFloat() }, 1f))
        assertEquals("hjkl", moved("asdfghjkl", List(9) { 0.5f + it }, 1f))
        assertEquals("bnm", moved("zxcvbnm", List(7) { 1.5f + it }, 1f))
        assertFalse(KeyGap.shifts(0f, 1.5f, 10f))  // shift
        assertTrue(KeyGap.shifts(8.5f, 1.5f, 10f)) // delete
    }

    @Test fun theSpaceBarSpansTheGapAndNoLetterDoes() {
        assertTrue(KeyGap.spans(3f, 4f, 10f))
        assertFalse(KeyGap.shifts(3f, 4f, 10f))
        // Off-centre, it still only stretches: it isn't moved over as well.
        assertTrue(KeyGap.spans(3f, 5f, 10f)); assertFalse(KeyGap.shifts(3f, 5f, 10f))
        assertFalse(KeyGap.spans(4.5f, 1f, 10f)) // V, centred on the middle, stays whole on the left
    }

    @Test fun onlyAWideScreenGetsAGap() {
        assertEquals(16f * 2.5f, KeyGap.Small.px(842, 2.5f), 0.001f)
        assertEquals(0f, KeyGap.Large.px(411, 2.5f), 0.001f)
        assertEquals(0f, KeyGap.Off.px(842, 2.5f), 0.001f)
    }

    @Test fun savedKeys() {
        assertEquals(KeyGap.Medium, KeyGap.of("medium"))
        assertEquals(KeyGap.Off, KeyGap.of(null))
        assertEquals(KeyGap.Off, KeyGap.of("huge"))
    }
}
