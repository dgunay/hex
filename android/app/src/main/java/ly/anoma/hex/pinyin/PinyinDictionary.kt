package ly.anoma.hex.pinyin

import java.io.BufferedReader
import kotlin.math.ln

/** Labs › Keyboard › Pinyin's word list (assets/pinyin/zh.pinyin, built by android/scripts/build-pinyin-dictionary.py):
 * words by their syllables, in a trie whose edges are syllables, so the letters typed can be read against every
 * spelling the words have, whole syllables and initials alike ([matches]). */
internal class PinyinDictionary private constructor(private val root: Node, private val total: Double,
    /** Every syllable a word is spelled with. */
    val syllables: Set<String>) {
    /** A word, in both scripts: [simplified] null for a Traditional-only variant ("髮" beside "發" for 发), which
     * Simplified never offers. */
    class Entry(val simplified: String?, val traditional: String, val weight: Long) {
        fun text(traditional: Boolean) = if (traditional) this.traditional else simplified
    }

    /** One way to read the letters from a position: [entry] spelled by them up to [end], [partial] of its syllables
     * only begun (an initial such as "n" for ni, or a last syllable not finished yet), and its [score], a log
     * probability that counts each partial syllable against it. */
    class Match(val entry: Entry, val end: Int, val partial: Int, val score: Double)

    private class Node {
        var syllables: Array<String> = emptyArray()
        var children: Array<Node> = emptyArray()
        val words = ArrayList<Entry>(1)
        // Building only: the children by syllable, frozen into the arrays by [freeze].
        var building: HashMap<String, Node>? = HashMap()

        fun child(syllable: String): Node = building!!.getOrPut(syllable) { Node() }
        fun freeze() {
            val map = building ?: return
            building = null
            val keys = map.keys.sorted()
            syllables = keys.toTypedArray()
            children = Array(keys.size) { map.getValue(keys[it]) }
            words.trimToSize()
            children.forEach(Node::freeze)
        }
    }

    /** Every word the letters of [input] spell from [start], each with the furthest it reaches, best first within
     * the same [Match.end]. A syllable is read whole, by its initial alone ("zh" or "z" for zhong, "n" for ni) where
     * more letters follow, or by any beginning of it at the end of [input] ("hao" from "ha"), so "nh" and "nih" both
     * reach 你好. [traditional] picks the script; words without a form in it are left out. */
    fun matches(input: String, start: Int, traditional: Boolean, limit: Int = MATCH_LIMIT): List<Match> {
        val out = ArrayList<Match>()
        var visits = 0
        fun walk(node: Node, at: Int, partial: Int, depth: Int) {
            if (++visits > VISIT_LIMIT) return
            if (at > start) for (e in node.words) {
                if (e.text(traditional) == null) continue
                out.add(Match(e, at, partial, ln(e.weight / total) + partial * PARTIAL_COST))
            }
            if (at == input.length || depth == MAX_SYLLABLES) return
            val rest = input.length - at
            for (i in node.syllables.indices) {
                val s = node.syllables[i]
                val child = node.children[i]
                when {
                    input.startsWith(s, at) -> walk(child, at + s.length, partial, depth + 1)
                    // The end of the input: any beginning of the syllable ("ha" for hao).
                    s.length > rest && s.regionMatches(0, input, at, rest) -> walk(child, input.length, partial + 1, depth + 1)
                    else -> initial(s)?.let { i ->
                        if (input.startsWith(i, at)) walk(child, at + i.length, partial + 1, depth + 1)
                        // zh, ch and sh also go by their first letter alone ("zg" for 中国).
                        if (i.length == 2 && i[0] == input[at] && !input.startsWith(i, at)) walk(child, at + 1, partial + 1, depth + 1)
                    }
                }
            }
        }
        if (start < input.length) walk(root, start, 0, 0)
        return out.sortedWith(compareByDescending<Match> { it.end }.thenByDescending { it.score }).take(limit)
    }

    /** Words that start with [prefix] in [traditional]'s script, likeliest first: what often follows it (联想). */
    fun following(prefix: String, traditional: Boolean, limit: Int): List<Entry> {
        val list = (if (traditional) startsTraditional else startsSimplified)[prefix.firstOrNull() ?: return emptyList()]
            ?: return emptyList()
        return list.asSequence().filter { e -> e.text(traditional)!!.let { it.length > prefix.length && it.startsWith(prefix) } }
            .take(limit).toList()
    }
    private val startsSimplified = HashMap<Char, ArrayList<Entry>>()
    private val startsTraditional = HashMap<Char, ArrayList<Entry>>()

    companion object {
        /** A partial syllable costs as much as a word about 20 times less frequent. */
        private const val PARTIAL_COST = -3.0
        /** A Traditional variant after the usual one ("髮" after "發") counts a third as often. */
        private const val VARIANT_SHARE = 3
        const val MAX_SYLLABLES = 8
        private const val MATCH_LIMIT = 80
        /** Trie nodes one [matches] may visit, so a long run of initials stays quick. */
        private const val VISIT_LIMIT = 40_000

        /** The consonant a syllable starts with, its initial (zh, ch and sh are one), or null for one that starts with a
         * vowel ("an", "e"), whose first letter alone is too ambiguous to stand for it mid-word. */
        fun initial(syllable: String): String? = when {
            syllable.length > 2 && (syllable.startsWith("zh") || syllable.startsWith("ch") || syllable.startsWith("sh")) ->
                syllable.substring(0, 2)
            syllable.length > 1 && syllable[0] in "bpmfdtnlgkhjqxrzcsyw" -> syllable.substring(0, 1)
            else -> null
        }

        /** Reads the list's lines ("simplified TAB traditional TAB weight TAB syllables"). */
        fun read(reader: BufferedReader): PinyinDictionary {
            val root = Node()
            var total = 0.0
            val entries = ArrayList<Entry>(80_000)
            val syllables = HashSet<String>()
            reader.forEachLine { line ->
                if (line.isEmpty() || line[0] == '#') return@forEachLine
                val parts = line.split('\t')
                if (parts.size != 4) return@forEachLine
                val simplified = parts[0]
                val weight = parts[2].toLongOrNull() ?: return@forEachLine
                total += weight
                var node = root
                for (s in parts[3].split(' ')) { node = node.child(s); syllables.add(s) }
                val traditional = parts[1].ifEmpty { simplified }.split(' ')
                val first = Entry(simplified, traditional[0], weight)
                node.words.add(first); entries.add(first)
                for (t in traditional.drop(1)) Entry(null, t, maxOf(1, weight / VARIANT_SHARE)).also { node.words.add(it); entries.add(it) }
            }
            root.freeze()
            return PinyinDictionary(root, total, syllables).apply {
                // Entries are read likeliest first, so each first-character list is in that order already.
                for (e in entries) {
                    val s = e.simplified
                    if (s != null && s.length > 1) startsSimplified.getOrPut(s[0]) { ArrayList() }.add(e)
                    if (e.traditional.length > 1) startsTraditional.getOrPut(e.traditional[0]) { ArrayList() }.add(e)
                }
            }
        }
    }
}
