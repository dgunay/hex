package ly.anoma.hex.keyboard

import kotlin.math.exp
import kotlin.math.pow

/** Labs › Keyboard › Typing heat: how strongly the fire behind the keys is fed and how hot it is, from when keys were pressed
 * and nothing else. Each key kicks [height], which settles within about a second and a half. [heat] follows the pace kept
 * up over several seconds, against [usual], your own (keys a second), so one quick burst jumps but stays cool. */
internal class TypingHeat(usual: Double, private val learned: (Double) -> Unit = {}) {
    var usual = usual.coerceIn(SLOWEST, FASTEST)
        private set
    /** How fast the last keys came, 0 (none) to 1. */
    var height = 0.0
        private set
    /** 0 (blue) to 1 (red). */
    var heat = 0.0
        private set
    /** Keys a second, lately. */
    private var pace = 0.0
    private var at = 0L
    private var lastKey = 0L
    // The stretch of typing being measured for [usual]: its keys, and the time between them without the pauses.
    private var keys = 0
    private var typing = 0L

    /** [count] keys went in at [now] (ms): one, or a swiped word's worth ([SWIPED]). */
    fun key(now: Long, count: Int = 1) {
        advance(now)
        height = (height + KICK * count).coerceAtMost(1.0)
        pace += count / PACE_S
        val gap = now - lastKey
        if (lastKey != 0L && gap in 0..PAUSE_MS) { keys += count; typing += gap }
        lastKey = now
        if (keys >= STRETCH && typing > 0) {
            usual = (usual + (keys * 1000.0 / typing - usual) * LEARN).coerceIn(SLOWEST, FASTEST)
            keys = 0; typing = 0
            learned(usual)
        }
    }

    /** Settles and cools to [now]; whether typing still feeds the fire. */
    fun advance(now: Long): Boolean {
        val passed = now - at
        at = now
        if (passed !in 0..FORGET_MS) { height = 0.0; pace = 0.0; heat = 0.0; return false }
        var left = passed
        while (left > 0) {
            val s = minOf(left, STEP_MS) / 1000.0
            left -= STEP_MS
            height *= exp(-s / SETTLE_S)
            pace *= exp(-s / PACE_S)
            val target = ((pace / usual - COLD) / (HOT - COLD)).coerceIn(0.0, 1.0)
            heat += (target - heat) * (1 - exp(-s / if (target > heat) WARM_S else COOL_S))
        }
        if (height < FLAT) height = 0.0
        return height > 0
    }

    companion object {
        /** A thumb typist's 54 words a minute, until yours is known. */
        const val START = 4.5
        /** A swiped word counts as five keys, the usual length of a word. */
        const val SWIPED = 5
        private const val KICK = 0.2
        private const val SETTLE_S = 0.35
        private const val FLAT = 0.02
        private const val PACE_S = 3.0
        private const val WARM_S = 2.0
        private const val COOL_S = 7.0
        /** The shares of your usual pace that are blue and fully red. */
        private const val COLD = 0.4
        private const val HOT = 1.2
        private const val STEP_MS = 50L
        private const val FORGET_MS = 60_000L
        private const val PAUSE_MS = 2_000L
        private const val STRETCH = 40
        private const val LEARN = 0.1
        private const val SLOWEST = 1.0
        private const val FASTEST = 15.0

        private val STOPS = doubleArrayOf(0.15, 0.27, 0.4, 0.68, 0.92)
        private val COLORS = intArrayOf(0x2F7DF6, 0x2FB58A, 0xF2B705, 0xF97316, 0xE5322D)

        /** Blue, yellow, orange, red for [heat], as an opaque colour. Blue passes through green on its way to yellow, which
         * mixed straight is grey. */
        fun color(heat: Double): Int {
            val to = STOPS.indexOfFirst { heat <= it }
            if (to == 0) return OPAQUE or COLORS.first()
            if (to < 0) return OPAQUE or COLORS.last()
            val f = (heat - STOPS[to - 1]) / (STOPS[to] - STOPS[to - 1])
            var mixed = OPAQUE
            for (shift in intArrayOf(16, 8, 0)) {
                val a = ((COLORS[to - 1] shr shift and 0xFF) / 255.0).pow(2.2)
                val b = ((COLORS[to] shr shift and 0xFF) / 255.0).pow(2.2)
                mixed = mixed or (((a + (b - a) * f).pow(1 / 2.2) * 255 + 0.5).toInt() shl shift)
            }
            return mixed
        }
        private const val OPAQUE = 0xFF shl 24
    }
}
