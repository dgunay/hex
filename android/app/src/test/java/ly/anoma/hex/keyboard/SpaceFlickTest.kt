package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Labs › Keyboard › Pinyin: a quick flick along the space bar switches language; the cursor slide is unchanged. */
class SpaceFlickTest {
    private fun gesture() = SpaceGesture(start = 45f, step = 33f, stillSlop = 21f, flick = 80f)

    @Test fun aQuickFlickSwitchesAndTypesNoSpace() {
        val g = gesture()
        g.down(100f, 10f, 0, flicks = true)
        assertNull(g.move(190f, 12f, 90))
        assertTrue(g.flicked)
        assertNull(g.move(300f, 12f, 400)) // never becomes a cursor slide
        assertFalse(g.up())
    }

    @Test fun withoutThePinyinLabAFlickIsASpace() {
        val g = gesture()
        g.down(100f, 10f, 0)
        g.move(190f, 12f, 90)
        assertFalse(g.flicked)
        assertTrue(g.up())
    }

    @Test fun aSlowSlideStillMovesTheCursor() {
        val g = gesture()
        g.down(100f, 10f, 0, flicks = true)
        g.move(120f, 10f, 100)
        assertEquals(1, g.move(150f, 10f, 250))
        assertFalse(g.flicked)
        assertFalse(g.up())
    }

    @Test fun aShortDriftIsStillASpace() {
        val g = gesture()
        g.down(100f, 10f, 0, flicks = true)
        g.move(130f, 10f, 60)
        assertFalse(g.flicked)
        assertTrue(g.up())
    }

    @Test fun theLabelFollowsTheFingerAndDraggingBackSwitchesNothing() {
        val g = gesture()
        g.down(100f, 10f, 0, flicks = true)
        g.move(140f, 10f, 50)
        assertEquals(40f, g.offset)
        g.move(200f, 10f, 100)
        assertTrue(g.switches)
        g.move(400f, 10f, 600) // a flick follows the finger however long it is held
        assertEquals(300f, g.offset)
        g.move(120f, 10f, 700)
        assertFalse(g.switches)
        assertFalse(g.up())
    }

    @Test fun theLabelGoesHomeOnceItCanOnlyMoveTheCursor() {
        val g = gesture()
        g.down(100f, 10f, 0, flicks = true)
        g.move(120f, 10f, 100)
        assertEquals(20f, g.offset)
        g.move(150f, 10f, 250)
        assertEquals(0f, g.offset)
    }
}
