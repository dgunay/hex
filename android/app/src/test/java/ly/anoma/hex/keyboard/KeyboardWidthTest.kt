package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardWidthTest {
    // An unfolded Fold (1968 px at 340 dpi: 2.125, 926 dp) leaves the keys a phone's 411 dp in the middle.
    @Test fun anOpenedFoldableKeepsAPhonesWidthCentred() {
        val side = KeyboardWidth.Phone.side(1968, 2.125f)
        assertEquals(((1968 - 411 * 2.125f) / 2).toInt(), side)
    }

    // Its cover screen (1080 px at 420 dpi: 2.625, 411 dp) and any phone keep the whole width, at every choice.
    @Test fun aPhoneScreenKeepsTheWholeWidth() {
        for (w in KeyboardWidth.entries) assertEquals(w.name, 0, w.side(1080, 2.625f))
        assertEquals(0, KeyboardWidth.Full.side(1968, 2.125f))
        // A width wider than the screen leaves it whole too.
        assertEquals(0, KeyboardWidth.Wider.side(1400, 2.5f))
    }

    @Test fun savedByKey() {
        assertEquals(KeyboardWidth.Full, KeyboardWidth.of(null))
        assertEquals(KeyboardWidth.Wide, KeyboardWidth.of("wide"))
    }
}
