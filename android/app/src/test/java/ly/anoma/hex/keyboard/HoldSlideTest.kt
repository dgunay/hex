package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HoldSlideTest {
    @Test fun aSlideAwayFromTheHexKeysEndCancels() {
        assertTrue(HoldSlide.cancels(HoldSlide.progress(dx = -88f * 3, hexKeyLeft = false, density = 3f), armed = false))
        assertTrue(HoldSlide.cancels(HoldSlide.progress(dx = 300f * 3, hexKeyLeft = true, density = 3f), armed = false))
    }

    @Test fun slidingBackKeepsTheDictation() {
        assertTrue(HoldSlide.cancels(0.9f, armed = true))
        assertFalse(HoldSlide.cancels(0.7f, armed = true))
        assertFalse(HoldSlide.cancels(0.9f, armed = false))
    }

    @Test fun lessThanThatOrTheOtherWayDoesNot() {
        assertFalse(HoldSlide.cancels(HoldSlide.progress(dx = -80f * 3, hexKeyLeft = false, density = 3f), armed = false))
        assertEquals(0.5f, HoldSlide.progress(dx = -44f * 3, hexKeyLeft = false, density = 3f), 0.001f)
        assertEquals(0f, HoldSlide.progress(dx = 500f, hexKeyLeft = false, density = 3f), 0f)
        assertEquals(0f, HoldSlide.progress(dx = -500f, hexKeyLeft = true, density = 3f), 0f)
    }
}
