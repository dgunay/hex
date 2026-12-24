package ly.anoma.hex.typing

import kotlin.math.exp
import kotlin.math.ln

/**
 * Labs › Keyboard › Words fix themselves as you type (iPhone Hex's LiveWordDecoder, #4351): reads the word being typed as
 * a whole, from every tap so far, after each letter. Nothing is settled until the word ends: a letter typed later can
 * change what an earlier tap is read as ("yhe" reads "the" at its third tap).
 *
 * It keeps a beam of letter strings, one letter a tap. Each is priced by how near its taps landed to its keys (a Gaussian
 * with a wide tail, so one stray tap never rules a word out) and by how likely a word starting with it is here: the word
 * list's frequencies and the word before. Both come as sums over a range of the sorted list ([LiveWordOdds]), so a tap
 * costs a few binary searches a string.
 *
 * It reads letters only. An apostrophe or an accent the keys didn't type is skipped over ("dont" is on the way to
 * "don't"), and space's own fix puts it in.
 */
internal class LiveWordDecoder(private val odds: LiveWordOdds, private val keyboard: Keyboard, previous: Int,
                               private val own: Lexicon?) {
    /** The letter keys the taps are read against: each one's centre, and the codes it types (its own letter and the
     * accented forms that have no key). */
    class Keyboard(grid: KeyGrid, model: TypingModel) {
        val letters: IntArray
        val codes: Array<IntArray>
        private val x: DoubleArray
        private val y: DoubleArray
        private val pitchX = grid.pitchX
        private val pitchY = grid.pitchY
        private val indices = IntArray(model.alphabet + 1) { -1 }

        init {
            val centres = grid.centres.mapNotNull { (c, p) -> model.code(c).takeIf { it != 0 && it != model.apostrophe }?.let { it to p } }
                .sortedBy { it.first }
            letters = IntArray(centres.size) { centres[it].first }
            x = DoubleArray(centres.size) { centres[it].second.x }
            y = DoubleArray(centres.size) { centres[it].second.y }
            for ((i, c) in letters.withIndex()) indices[c] = i
            val typed = Array(letters.size) { ArrayList<Int>() }
            for (code in 1..model.alphabet) if (code != model.apostrophe) {
                val key = indices[code].takeIf { it >= 0 } ?: indices[model.bases[code]]
                if (key >= 0) typed[key].add(code)
            }
            codes = Array(letters.size) { typed[it].toIntArray() }
        }

        fun index(code: Int) = if (code in indices.indices) indices[code] else -1

        fun cost(key: Int, tap: KeyPoint): Double {
            val dx = (tap.x - x[key]) / pitchX / SIGMA_X
            val dy = (tap.y - y[key]) / pitchY / SIGMA_Y
            val square = dx * dx + dy * dy
            val wide = TAIL_SPREAD * TAIL_SPREAD
            return -ln((1 - TAIL) * exp(-0.5 * square) + TAIL / wide * exp(-0.5 * square / wide))
        }
    }

    /** Words sharing the letters read so far: [spans] are ranges of a sorted list, each lo, hi and the depth they agree
     * to, three ints a range. */
    private class Hypothesis(val letters: IntArray, val touch: Double, val words: IntArray, val own: IntArray) {
        var cost = 0.0
        val isWordStart get() = words.isNotEmpty() || own.isNotEmpty()
    }

    private val model = odds.model
    private val pairs = odds.pairs(previous)
    private var typed = Hypothesis(IntArray(0), 0.0, intArrayOf(0, model.size, 0),
        if (own == null || own.size == 0) IntArray(0) else intArrayOf(0, own.size, 0))
    private var beam = listOf(typed)

    val length get() = typed.letters.size

    /** The word so far, one tap longer. [letter] is the key the tap typed. False when it can't be read here (a letter no
     * key has, a word past [LONGEST]): the word is left alone then. */
    fun add(tap: KeyPoint, letter: Int): Boolean {
        val key = keyboard.index(letter)
        if (typed.letters.size >= LONGEST || key < 0) return false
        val touch = DoubleArray(keyboard.letters.size) { keyboard.cost(it, tap) }
        typed = extended(typed, key, touch[key])
        val near = touch.indices.sortedBy { touch[it] }.take(KEYS)
        val next = ArrayList<Hypothesis>(beam.size * near.size + 1)
        for (h in beam) for (k in near) next.add(extended(h, k, touch[k]))
        next.sortBy { it.cost }
        if (next.size > BEAM) next.subList(BEAM, next.size).clear()
        if (next.none { it.letters.contentEquals(typed.letters) }) next.add(typed)
        beam = next
        return true
    }

    /** What the word reads as now: the letters typed unless a start of real words beats them. */
    fun reading(): IntArray {
        if (own?.has(typed.own) == true || odds.startsBlocked(typed.words)) return typed.letters
        val best = beam.firstOrNull { it.isWordStart } ?: return typed.letters
        return if (typed.cost - best.cost >= MARGIN) best.letters else typed.letters
    }

    /** What the taps read as now that the word has ended: the likeliest whole word, or the letters typed when none beats
     * them. [known]: those letters are a word themselves. */
    fun finished(known: Boolean): IntArray {
        var best: Hypothesis? = null; var bestCost = Double.POSITIVE_INFINITY
        for (h in beam) if (model.has(h.words) || own?.has(h.own) == true) {
            val cost = cost(h, ends = true)
            if (cost < bestCost) { best = h; bestCost = cost }
        }
        val margin = if (known) KNOWN_MARGIN else MARGIN
        return if (best != null && cost(typed, ends = true) - bestCost >= margin) best.letters else typed.letters
    }

    private fun Lexicon.has(spans: IntArray): Boolean {
        for (i in spans.indices step 3) if (length(spans[i]) == spans[i + 2]) return true
        return false
    }

    /** The language cost of the letters as a word's start, or with [ends] as the whole word, with the taps' own. */
    private fun cost(h: Hypothesis, ends: Boolean): Double {
        var listed = 0.0; var paired = 0.0
        for (i in h.words.indices step 3) {
            val lo = h.words[i]
            if (ends && model.length(lo) != h.words[i + 2]) continue
            val hi = if (ends) lo + 1 else h.words[i + 1]
            listed += odds.share(lo, hi)
            if (pairs != null) paired += pairs.share(lo, hi)
        }
        var share = if (pairs == null) listed else (1 - PAIR_SHARE) * listed + PAIR_SHARE * paired
        if (h.own.isNotEmpty() && (!ends || own?.has(h.own) == true)) share = maxOf(share, OWN_WORD)
        val unknown = UNKNOWN_SHARE * exp(-UNKNOWN_LETTER * (h.letters.size + if (ends) 1 else 0))
        return h.touch - LM_WEIGHT * ln((1 - UNKNOWN_SHARE) * share + unknown + 1e-13)
    }

    private fun extended(from: Hypothesis, key: Int, touch: Double): Hypothesis {
        val letters = from.letters.copyOf(from.letters.size + 1).also { it[from.letters.size] = keyboard.letters[key] }
        return Hypothesis(letters, from.touch + touch, narrowed(from.words, key, model),
            if (own == null || from.own.isEmpty()) NONE else narrowed(from.own, key, own)).also { it.cost = cost(it, ends = false) }
    }

    private var room = IntArray(24)
    /** [spans] one letter on: through the key's own letter and its accents, and past an apostrophe that comes first. */
    private fun narrowed(spans: IntArray, key: Int, list: Lexicon): IntArray {
        if (spans.isEmpty()) return NONE
        var n = 0
        fun push(lo: Int, hi: Int, depth: Int) {
            for (code in keyboard.codes[key]) {
                val child = list.child(lo, hi, depth, code)
                if (child == 0L) continue
                if (n + 3 > room.size) room = room.copyOf(room.size * 2)
                room[n++] = (child ushr 32).toInt(); room[n++] = child.toInt(); room[n++] = depth + 1
            }
        }
        for (i in spans.indices step 3) {
            val lo = spans[i]; val hi = spans[i + 1]; val depth = spans[i + 2]
            push(lo, hi, depth)
            if (depth == 0 || model.apostrophe == 0) continue
            val child = list.child(lo, hi, depth, model.apostrophe)
            if (child != 0L) push((child ushr 32).toInt(), child.toInt(), depth + 1)
        }
        return if (n == 0) NONE else room.copyOf(n)
    }

    companion object {
        /** iPhone Hex's parameters. Touch spread as a share of the key pitch; the tail is the share of taps that land
         * [TAIL_SPREAD] times as wide. */
        private const val SIGMA_X = 0.27
        private const val SIGMA_Y = 0.24
        private const val TAIL = 0.1
        private const val TAIL_SPREAD = 3.0
        /** What the language odds weigh against the taps, and the word before's share of them. */
        private const val LM_WEIGHT = 0.9
        private const val PAIR_SHARE = 0.65
        /** The share of words the list doesn't have, and what each of their letters costs in nats. */
        private const val UNKNOWN_SHARE = 0.03
        private const val UNKNOWN_LETTER = 3.0
        /** One of your own words' share: e^-9. */
        private val OWN_WORD = exp(-9.0)
        /** Nats a reading must beat the letters the keys typed by to show in their place, and the same at the word's end
         * when those letters are a word themselves. */
        private const val MARGIN = 1.0
        private const val KNOWN_MARGIN = 4.0
        private const val BEAM = 20
        /** How many keys a tap may have meant, and the longest word read. */
        private const val KEYS = 7
        const val LONGEST = 24
        private val NONE = IntArray(0)
    }
}

/** The word list's frequencies added up in its own order, so the share of all words in any range (every word starting with
 * some letters is one) is one subtraction. Words never offered count for nothing: no reading is ever on its way to one. */
internal class LiveWordOdds(val model: TypingModel, val swears: Boolean) {
    private val sums = DoubleArray(model.size + 1)
    private val blocked: IntArray

    init {
        val never = ArrayList<Int>()
        for (i in 0 until model.size) {
            val skip = model.neverSuggest.blocks(i, swears)
            if (skip) never.add(i)
            sums[i + 1] = sums[i] + if (skip) 0.0 else exp(-model.unigramCost(i))
        }
        val total = sums[model.size]
        if (total > 0) for (i in sums.indices) sums[i] /= total
        blocked = never.toIntArray()
    }

    fun share(lo: Int, hi: Int) = sums[hi] - sums[lo]

    /** Whether a word never offered starts with these letters: they are left as typed. */
    fun startsBlocked(spans: IntArray): Boolean {
        for (i in spans.indices step 3) {
            val at = blocked.binarySearch(spans[i]).let { if (it < 0) -it - 1 else it }
            if (at < blocked.size && blocked[at] < spans[i + 1]) return true
        }
        return false
    }

    /** What follows one word, added up the same way; null when the list has nothing after it. */
    fun pairs(previous: Int): Pairs? = if (previous < 0) null else model.followers(previous).takeIf { it.isNotEmpty() }?.let { Pairs(it, previous) }

    inner class Pairs(private val words: IntArray, previous: Int) {
        private val sums = DoubleArray(words.size + 1)
        init {
            for ((i, w) in words.withIndex())
                sums[i + 1] = sums[i] + if (model.neverSuggest.blocks(w, swears, previous)) 0.0 else exp(-model.pairCost(previous, w))
            // The list keeps the commoner followers only: some share is always left to the rest.
            val total = sums[words.size]
            if (total > 0.9) for (i in sums.indices) sums[i] *= 0.9 / total
        }
        private fun position(word: Int) = words.binarySearch(word).let { if (it < 0) -it - 1 else it }
        fun share(lo: Int, hi: Int) = sums[position(hi)] - sums[position(lo)]
    }
}
