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

    @Test fun aBurstJumpsButStaysCool() {
        val heat = TypingHeat(4.5)
        heat.type(10.0, 0.6)
        assertTrue("height ${heat.height}", heat.height > 0.6)
        assertTrue("heat ${heat.heat}", heat.heat < 0.3)
    }

    @Test fun aPaceAboveYourOwnTurnsRedAndYourOwnDoesNot() {
        val quick = TypingHeat(4.5)
        quick.type(6.0, 12.0)
        assertTrue("quick ${quick.heat}", quick.heat > 0.92)
        val usual = TypingHeat(4.5)
        usual.type(4.5, 12.0)
        assertTrue("usual ${usual.heat}", usual.heat in 0.5..0.9)
        // The same pace is slow for someone quicker.
        val quicker = TypingHeat(9.0)
        quicker.type(4.5, 12.0)
        assertTrue("quicker ${quicker.heat}", quicker.heat < 0.3)
    }

    @Test fun aPauseStarvesTheFireButCoolsItOnlyALittle() {
        val heat = TypingHeat(4.5)
        heat.type(6.0, 12.0)
        val hot = heat.heat
        now += 1_500
        assertFalse(heat.advance(now))
        assertEquals(0.0, heat.height, 0.0)
        assertTrue("cooled to ${heat.heat} from $hot", heat.heat > hot * 0.8)
        now += 30_000; heat.advance(now)
        assertTrue(heat.heat < 0.1)
    }

    @Test fun theUsualPaceFollowsYoursAndIgnoresPauses() {
        var saved = 0.0
        val heat = TypingHeat(4.5) { saved = it }
        repeat(60) { heat.type(7.0, 6.0); now += 20_000 }
        assertEquals(7.0, heat.usual, 0.4)
        assertEquals(heat.usual, saved, 0.0)
    }

    @Test fun theColoursRunFromBlueToRed() {
        assertEquals(0xFF2F7DF6.toInt(), TypingHeat.color(0.0))
        assertEquals(0xFFF2B705.toInt(), TypingHeat.color(0.4))
        assertEquals(0xFFF97316.toInt(), TypingHeat.color(0.68))
        assertEquals(0xFFE5322D.toInt(), TypingHeat.color(1.0))
    }
}
