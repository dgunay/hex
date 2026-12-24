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

    @Test fun onlyAStreakLightsIt() {
        val heat = TypingHeat(4.5)
        heat.type(10.0, 1.5)
        assertFalse("a burst", heat.lit)
        now += 20_000
        heat.type(6.0, 4.0)
        assertFalse("four quick seconds", heat.lit)
        heat.type(6.0, 3.0)
        assertTrue("seven", heat.lit)
        // An easy pace never does, however long; nor does the same speed for someone quicker.
        for ((usual, speed) in listOf(4.5 to 3.6, 9.0 to 6.5)) {
            val other = TypingHeat(usual)
            other.type(speed, 30.0)
            assertFalse("$speed against $usual", other.lit)
            assertEquals(0.0, other.heat, 0.0)
        }
    }

    @Test fun onceOutItTakesAnotherStreak() {
        val heat = TypingHeat(4.5)
        heat.type(7.0, 15.0)
        assertTrue("${heat.heat}", heat.heat > 0.8)
        now += 8_000; heat.advance(now)
        assertFalse(heat.lit)
        heat.type(7.0, 2.0)
        assertFalse(heat.lit)
    }

    @Test fun itNeverJumps() {
        val heat = TypingHeat(4.5)
        var before = 0.0
        fun frames(ms: Long, everyKey: Long?) = repeat((ms / 16).toInt()) {
            now += 16
            if (everyKey != null && it * 16L % everyKey < 16) heat.key(now) else heat.advance(now)
            assertTrue("${heat.heat} after $before", kotlin.math.abs(heat.heat - before) < 0.02)
            before = heat.heat
        }
        frames(15_000, everyKey = 150)
        assertTrue(heat.heat > 0.9)
        // Between two words, and then a real stop.
        frames(700, everyKey = null)
        assertTrue("a short pause left ${heat.heat}", heat.heat > 0.7)
        frames(2_000, everyKey = null)
        assertTrue("dying down ${heat.heat}", heat.heat in 0.0..0.5)
        frames(2_000, everyKey = null)
        assertTrue("out ${heat.heat}", heat.heat < 0.05)
        frames(25_000, everyKey = null)
        assertFalse(heat.advance(now))
        assertEquals(0.0, heat.heat, 0.0)
    }

    @Test fun theUsualPaceFollowsYoursAndIgnoresPauses() {
        var saved = 0.0
        val heat = TypingHeat(4.5) { saved = it }
        repeat(10) { heat.type(7.0, 6.0); now += 20_000 }
        assertTrue("a few streaks: ${heat.usual}", heat.usual < 5.1)
        repeat(300) { heat.type(7.0, 6.0); now += 20_000 }
        assertEquals(7.0, heat.usual, 0.4)
        assertEquals(heat.usual, saved, 0.0)
    }
}
