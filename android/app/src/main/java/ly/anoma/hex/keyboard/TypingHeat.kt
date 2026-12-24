package ly.anoma.hex.keyboard

import kotlin.math.exp

/** Labs › Keyboard › Typing heat: how tall the fire behind the keys burns, from when keys were pressed and nothing else.
 * Nothing burns until a hot streak lights it: [usual], your own pace (keys a second), or faster, and kept up. Then
 * [heat] trails your average pace of the last several seconds, against [usual], and eases both
 * ways, so no single key shows. It falls quicker than it builds, and quicker still once you stop. */
internal class TypingHeat(usual: Double, private val learned: (Double) -> Unit = {}) {
    var usual = usual.coerceIn(SLOWEST, FASTEST)
        private set
    /** 0 (out) to 1 (as tall as it gets). */
    var heat = 0.0
        private set
    /** A streak lit the fire, and it hasn't gone out since. */
    var lit = false
        private set
    /** How long the pace has been a streak's, in seconds. */
    private var streak = 0.0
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

    /** Moves on to [now]; whether the fire is lit. */
    fun advance(now: Long): Boolean {
        val passed = now - at
        at = now
        if (passed !in 0..FORGET_MS) { pace = 0.0; streak = 0.0; out(); return false }
        var left = passed
        var clock = now - passed
        while (left > 0) {
            val s = minOf(left, STEP_MS) / 1000.0
            left -= STEP_MS
            // Longer than the gap between two words: you have stopped, rather than slowed.
            clock += minOf(left + STEP_MS, STEP_MS)
            pace *= exp(-s / if (clock - lastKey > STOPPED_MS) STOPPED_S else PACE_S)
            if (!lit) {
                // A slower moment costs the streak rather than ending it.
                streak = if (pace / usual >= STREAK) streak + s else (streak - 2 * s).coerceAtLeast(0.0)
                if (streak < STREAK_S) continue
                lit = true; streak = 0.0
            }
            val target = ((pace / usual - COLD) / (HOT - COLD)).coerceIn(0.0, 1.0)
            val follow = 1 - exp(-s / if (target < eased) FALL_S else RISE_S)
            eased += (target - eased) * follow
            heat += (eased - heat) * follow
        }
        if (lit && heat < OUT && eased < OUT && pace / usual <= COLD) out()
        return lit
    }
    private fun out() { lit = false; eased = 0.0; heat = 0.0 }

    companion object {
        /** A thumb typist's 54 words a minute, until yours is known. */
        const val START = 4.5
        /** A swiped word counts as five keys, the usual length of a word. */
        const val SWIPED = 5
        private const val PACE_S = 3.5
        private const val STOPPED_MS = 700L
        private const val STOPPED_S = 1.0
        private const val RISE_S = 1.2
        private const val FALL_S = 0.45
        private const val OUT = 0.004
        /** The share of your usual pace that is a streak, and how long the average must hold it to light the fire. The
         * average itself takes several seconds to get there, so this is five to seven seconds of fast typing in all. */
        private const val STREAK = 0.95
        private const val STREAK_S = 1.0
        /** The shares of your usual pace where a lit fire goes out and where it is at its tallest. */
        private const val COLD = 0.55
        private const val HOT = 1.35
        private const val STEP_MS = 50L
        private const val FORGET_MS = 60_000L
        private const val PAUSE_MS = 2_000L
        private const val STRETCH = 40
        /** Slow, over thousands of keys: chasing streaks mustn't make the next one harder to earn. */
        private const val LEARN = 0.02
        private const val SLOWEST = 1.0
        private const val FASTEST = 15.0
    }
}
