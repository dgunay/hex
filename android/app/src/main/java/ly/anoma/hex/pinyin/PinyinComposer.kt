package ly.anoma.hex.pinyin

/** Labs › Keyboard › Pinyin: the letters typed but not yet chosen, which stay in the keyboard (the field gets only the
 * characters picked), what they could be, and the picks made from them so far. [traditional] is the script candidates
 * are written in, read each time. */
internal class PinyinComposer(private val dictionary: PinyinDictionary, private val traditional: () -> Boolean) {
    /** A candidate: its [text], and how many of the letters, from the first, it takes. [latin]: the letters as typed. */
    class Candidate(val text: String, val length: Int, val latin: Boolean = false)

    /** What Delete did: took a letter, gave a pick's letters back (its [text] is to come out of the field), or nothing. */
    sealed interface Removed {
        object Letter : Removed
        class Pick(val text: String) : Removed
        object Nothing : Removed
    }

    private val letters = StringBuilder()
    /** The picks taken from the front of the letters, oldest first: what went in and the letters it took. */
    private val picks = ArrayList<Pair<String, String>>()
    /** The last change was a pick, so Delete gives its letters back. */
    private var justPicked = false
    private var cached: List<Candidate>? = null

    val composing get() = letters.isNotEmpty()
    val typed get() = letters.toString()

    /** Adds a letter; false when the letters are already as long as they go ([MAX_LETTERS]) or it isn't a-z. */
    fun add(letter: Char): Boolean {
        val c = letter.lowercaseChar()
        if (c !in 'a'..'z' || letters.length >= MAX_LETTERS) return false
        letters.append(c); justPicked = false; cached = null
        return true
    }

    fun removeLast(): Removed {
        cached = null
        if (justPicked && picks.isNotEmpty()) {
            val (text, spelled) = picks.removeAt(picks.size - 1)
            letters.insert(0, spelled); justPicked = picks.isNotEmpty()
            return Removed.Pick(text)
        }
        if (letters.isEmpty()) return Removed.Nothing
        letters.setLength(letters.length - 1); justPicked = false
        if (letters.isEmpty()) picks.clear()
        return Removed.Letter
    }

    /** Takes [candidate]'s letters off the front. True when none are left, which ends this composing. */
    fun pick(candidate: Candidate): Boolean {
        val n = candidate.length.coerceIn(1, letters.length)
        picks.add(candidate.text to letters.substring(0, n))
        letters.delete(0, n); cached = null
        if (letters.isEmpty()) { clear(); return true }
        justPicked = true
        return false
    }

    fun clear() { letters.setLength(0); picks.clear(); justPicked = false; cached = null }

    /** The candidates, best first: the likeliest reading of all the letters when it takes more than one word ("nihaoma"
     * as 你好吗), then each word the letters start with, furthest-reaching first, then the letters as typed. */
    fun candidates(limit: Int = CANDIDATES): List<Candidate> {
        cached?.let { return it }
        val input = letters.toString()
        if (input.isEmpty()) return emptyList()
        val t = traditional()
        val out = LinkedHashMap<String, Candidate>()
        sentence(input, t)?.let { out[it.text] = it }
        // Words that end where a syllable of the letters ends come first: in "nihaoma", 你 (ni) before 你会 (ni h…),
        // which reads the h of hao as an initial alone.
        val ends = boundaries(input)
        for (m in dictionary.matches(input, 0, t).sortedWith(compareByDescending<PinyinDictionary.Match> { it.end in ends })) {
            val text = m.entry.text(t)!!
            if (text !in out) out[text] = Candidate(text, m.end)
            if (out.size >= limit - 1) break
        }
        if (input !in out) out[input] = Candidate(input, input.length, latin = true)
        return out.values.toList().also { cached = it }
    }

    /** The likeliest way to write all of [input] as two or more words in a row (Viterbi over the words each position
     * starts), or null when one word already does or the letters can't all be read. */
    private fun sentence(input: String, traditional: Boolean): Candidate? {
        val n = input.length
        val score = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }
        val from = IntArray(n + 1) { -1 }
        val word = arrayOfNulls<String>(n + 1)
        score[0] = 0.0
        for (i in 0 until n) {
            if (score[i] == Double.NEGATIVE_INFINITY) continue
            val best = HashMap<Int, PinyinDictionary.Match>()
            for (m in dictionary.matches(input, i, traditional, limit = Int.MAX_VALUE))
                if ((best[m.end]?.score ?: Double.NEGATIVE_INFINITY) < m.score) best[m.end] = m
            for ((end, m) in best) {
                val s = score[i] + m.score + WORD_COST
                if (s > score[end]) { score[end] = s; from[end] = i; word[end] = m.entry.text(traditional) }
            }
        }
        if (from[n] <= 0) return null
        val parts = ArrayList<String>()
        var at = n
        while (at > 0) { parts.add(word[at]!!); at = from[at] }
        return Candidate(parts.reversed().joinToString(""), n)
    }

    /** The letters as syllables, the way the strip shows them ("ni'hao'm"): the fewest syllables, whole ones where
     * they can be, the last one possibly only begun. */
    fun spelled(): String = split(letters.toString()).joinToString("'")

    /** Where [input]'s syllables end, as [spelled] splits it. */
    private fun boundaries(input: String): Set<Int> {
        var at = 0
        return split(input).mapTo(HashSet()) { at += it.length; at }
    }

    private fun split(input: String): List<String> {
        val n = input.length
        if (n == 0) return emptyList()
        val count = IntArray(n + 1) { Int.MAX_VALUE }
        val from = IntArray(n + 1) { -1 }
        count[0] = 0
        for (i in 0 until n) {
            if (count[i] == Int.MAX_VALUE) continue
            for (j in i + 1..minOf(n, i + LONGEST_SYLLABLE)) {
                val piece = input.substring(i, j)
                val whole = piece in dictionary.syllables
                val begun = j == n && dictionary.syllables.any { it.startsWith(piece) }
                if ((whole || begun) && count[i] + 1 < count[j]) { count[j] = count[i] + 1; from[j] = i }
            }
            // A letter no syllable can take stands on its own, so the rest still splits.
            if (count[i] + 2 < count[i + 1]) { count[i + 1] = count[i] + 2; from[i + 1] = i }
        }
        val parts = ArrayList<String>()
        var at = n
        while (at > 0) { parts.add(input.substring(from[at], at)); at = from[at] }
        return parts.reversed()
    }

    /** What often follows [before] (联想): the rest of the words that start with its last two characters, then its last
     * one, likeliest first. */
    fun following(before: String, limit: Int = FOLLOWING): List<String> {
        val t = traditional()
        val out = LinkedHashSet<String>()
        for (k in 2 downTo 1) {
            if (before.length < k) continue
            val tail = before.takeLast(k)
            if (tail.any { !isHan(it) }) continue
            for (e in dictionary.following(tail, t, limit)) out.add(e.text(t)!!.substring(k))
            if (out.size >= limit) break
        }
        return out.take(limit)
    }

    companion object {
        const val MAX_LETTERS = 40
        const val CANDIDATES = 60
        const val FOLLOWING = 20
        /** A word joined on costs as much as one about 1,000 times less likely, so a reading takes as few words as it can. */
        private const val WORD_COST = -7.0
        private const val LONGEST_SYLLABLE = 6

        fun isHan(c: Char) = Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN
    }
}
