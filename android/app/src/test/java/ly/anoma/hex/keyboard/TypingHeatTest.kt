package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypingHeatTest {
    private var now = 1_000L
    private fun TypingHeat.type(keysPerSecond: Double, seconds: Double) = repeat((keysPerSecond * seconds).toInt()) {
        now += (1000 / keysPerSecond).toLong(); key(now)
    }

    @Test fun aBurstBarelyShows() {
        val heat = TypingHeat(4.5)
        heat.type(10.0, 0.6)
        assertTrue("heat ${heat.heat}", heat.heat < 0.1)
    }

    @Test fun aPaceAboveYourOwnBurnsTallestAndYourOwnNearlySo() {
        val quick = TypingHeat(4.5)
        quick.type(6.5, 20.0)
        assertTrue("quick ${quick.heat}", quick.heat > 0.95)
        val usual = TypingHeat(4.5)
        usual.type(4.5, 20.0)
        assertTrue("usual ${usual.heat}", usual.heat in 0.6..0.9)
        // The same pace is slow for someone quicker.
        val quicker = TypingHeat(9.0)
        quicker.type(4.5, 20.0)
        assertTrue("quicker ${quicker.heat}", quicker.heat < 0.5)
    }

    @Test fun itNeverJumps() {
        val heat = TypingHeat(4.5)
        var before = 0.0
        fun frames(ms: Long, everyKey: Long?) = repeat((ms / 16).toInt()) {
            now += 16
            if (everyKey != null && it * 16L % everyKey < 16) heat.key(now) else heat.advance(now)
            assertTrue("${heat.heat} after $before", kotlin.math.abs(heat.heat - before) < 0.01)
            before = heat.heat
        }
        frames(15_000, everyKey = 150)
        assertTrue(heat.heat > 0.9)
        frames(1_500, everyKey = null)
        assertTrue("a short pause left ${heat.heat}", heat.heat > 0.7)
        frames(6_000, everyKey = null)
        assertTrue("dying down ${heat.heat}", heat.heat in 0.05..0.5)
        frames(25_000, everyKey = null)
        assertFalse(heat.advance(now))
        assertEquals(0.0, heat.heat, 0.0)
    }

    @Test fun theUsualPaceFollowsYoursAndIgnoresPauses() {
        var saved = 0.0
        val heat = TypingHeat(4.5) { saved = it }
        repeat(60) { heat.type(7.0, 6.0); now += 20_000 }
        assertEquals(7.0, heat.usual, 0.4)
        assertEquals(heat.usual, saved, 0.0)
    }
}
