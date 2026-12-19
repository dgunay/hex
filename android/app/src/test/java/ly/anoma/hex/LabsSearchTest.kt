package ly.anoma.hex

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Labs' search: a lab shows when every word typed is in its name or description, whatever the case. */
class LabsSearchTest {
    @Test fun everyWordInTheNameOrDescription() {
        assertTrue(LabsSearch.matches("voice bars", "Voice bars across the keyboard", null))
        assertTrue(LabsSearch.matches("BARS keyboard", "Voice bars across the keyboard", null))
        assertTrue(LabsSearch.matches("cvv", "Number pad for card codes", "A text box whose label names a card's security code (CVV, CVC)"))
        assertTrue(LabsSearch.matches("  hex   button ", "Hex button beside the keys", null))
        assertFalse(LabsSearch.matches("voice gap", "Voice bars across the keyboard", null))
        assertFalse(LabsSearch.matches("swipe", "Middle gap", "On a wide screen the keys part a little"))
    }
}
