package ly.anoma.hex.keyboard

import kotlin.math.exp

/** Labs › Keyboard › Typing heat: how tall the fire behind the keys burns, from when keys were pressed and nothing else.
 * [heat] trails your average pace of the last several seconds, against [usual], your own (keys a second), and eases both
 * ways: no single key shows, a burst barely does, and the fire dies down over several seconds once you stop. */
internal class TypingHeat(usual: Double, private val learned: (Double) -> Unit = {}) {
    var usual = usual.coerceIn(SLOWEST, FASTEST)
        private set
    /** 0 (out) to 1 (as tall as it gets). */
    var heat = 0.0
        private set
    /** Keys a second, lately. */
    private var pace = 0.0
    // What [heat] itself follows: easing twice is what makes the fire's start as gentle as its end.
    private var eased = 0.0
    private var at = 0L
    private var lastKey = 0L
    // The stretch of typing being measured for [usual]: its keys, and the time between them without the pauses.
    private var keys = 0
    private var typing = 0L

    /** [count] keys went in at [now] (ms): one, or a swiped word's worth ([SWIPED]). */
    fun key(now: Long, count: Int = 1) {
        advance(now)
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

    /** Moves on to [now]; whether anything burns, or is about to. */
    fun advance(now: Long): Boolean {
        val passed = now - at
        at = now
        if (passed !in 0..FORGET_MS) { pace = 0.0; eased = 0.0; heat = 0.0; return false }
        var left = passed
        while (left > 0) {
            val s = minOf(left, STEP_MS) / 1000.0
            left -= STEP_MS
            pace *= exp(-s / PACE_S)
            val target = ((pace / usual - COLD) / (HOT - COLD)).coerceIn(0.0, 1.0)
            val follow = 1 - exp(-s / EASE_S)
            eased += (target - eased) * follow
            heat += (eased - heat) * follow
        }
        if (heat < OUT && eased < OUT && pace / usual <= COLD) { heat = 0.0; eased = 0.0; return false }
        return true
    }

    companion object {
        /** A thumb typist's 54 words a minute, until yours is known. */
        const val START = 4.5
        /** A swiped word counts as five keys, the usual length of a word. */
        const val SWIPED = 5
        private const val PACE_S = 4.0
        private const val EASE_S = 1.2
        private const val OUT = 0.004
        /** The shares of your usual pace where the fire starts and where it is at its tallest. */
        private const val COLD = 0.1
        private const val HOT = 1.2
        private const val STEP_MS = 50L
        private const val FORGET_MS = 60_000L
        private const val PAUSE_MS = 2_000L
        private const val STRETCH = 40
        private const val LEARN = 0.1
        private const val SLOWEST = 1.0
        private const val FASTEST = 15.0
    }
}
