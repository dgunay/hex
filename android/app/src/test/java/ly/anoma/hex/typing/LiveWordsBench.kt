package ly.anoma.hex.typing

import java.io.File
import java.text.Normalizer
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Labs › Keyboard › Words fix themselves as you type, off and on, on the typing gate's held-out sentences: the share of
 * words wrong just before their space and after it, of right letters, and what a letter costs. "clean" types every
 * sentence on its keys' centres, where any wrong word is one the keyboard broke. Runs only with HEX_BENCH_LIVE set (to
 * the languages, "en,de"); HEX_BENCH_NEURAL also reads with Neural autocorrect's model (android/.dev/lm). */
class LiveWordsBench {
    private fun rows(lang: String) = when (lang) {
        "de" -> listOf("qwertzuiopü", "asdfghjklöä", "yxcvbnm")
        "fr" -> listOf("azertyuiop", "qsdfghjklm", "wxcvbn'")
        "es" -> listOf("qwertyuiop", "asdfghjklñ", "zxcvbnm")
        else -> listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    }
    private fun plain(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).filter { it.isLetter() && it.code < 0x300 || it == 'ß' }
    private fun words(s: String) = s.lowercase().replace('’', '\'').trim().split(Regex("\\s+")).map { it.trimEnd('.', ',', '!', '?', ';', ':') }.filter { it.isNotEmpty() }
    private fun edits(a: List<String>, b: List<String>): Int {
        val d = IntArray(b.size + 1) { it }
        for (i in 1..a.size) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.size) { val old = d[j]; d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1); prev = old }
        }
        return d[b.size]
    }

    @Test fun bench() {
        val langs = System.getenv("HEX_BENCH_LIVE"); assumeTrue(langs != null)
        val neural = if (System.getenv("HEX_BENCH_NEURAL") == null) null else {
            System.setProperty("hex.typing.lib", File("../.dev/lm/host/build/libhextyping.so").absolutePath)
            NeuralModel.open(File("../.dev/lm/dl/SmolLM2-135M.Q8_0.gguf").absolutePath, 4) ?: error("model didn't load")
        }
        val every = System.getenv("HEX_BENCH_EVERY")?.toInt() ?: 1
        for (lang in langs!!.split(',')) {
            val assets = File("src/main/assets/typing")
            val decoder = SpatialDecoder(TypingModel.file(File(assets, "$lang.hextm"), lang))
            decoder.strong = System.getenv("HEX_BENCH_STRONG") != null
            if (lang == "en") decoder.neural = neural
            var t = System.nanoTime(); decoder.prepareLive(false); val prepared = (System.nanoTime() - t) / 1e6
            val pitch = if (lang == "de") 36.0 else 39.5
            val centres = buildMap { for ((row, letters) in rows(lang).withIndex()) for ((i, c) in letters.withIndex())
                if (c != '\'') put(c, KeyPoint(201 + (i - (letters.length - 1) / 2.0) * pitch, 66.5 + 56 * row)) }
            val grid = KeyGrid(centres, pitch, 56.0, KeyRect(64.76, 212.0, 303.1, 257.0))
            fun near(hit: Char, x: Double, y: Double): Map<Char, Double> = centres.entries.filter { it.key != hit.lowercaseChar() }
                .associate { (c, p) -> (if (hit.isUpperCase()) c.uppercaseChar() else c) to hypot(max(abs(x - p.x) - pitch / 2, 0.0), max(abs(y - p.y) - 28, 0.0)) }
                .filter { it.value < TypingWord.REACH }
            val lines = GZIPInputStream(File("../benchmark/typing/held-out/$lang.tsv.gz").inputStream()).bufferedReader().readLines()
                .filterIndexed { i, _ -> i % every == 0 }.map { it.split('\t') }
            for (clean in listOf(false, true)) for (live in listOf(false, true)) {
                var total = 0; var before = 0; var beforeAll = 0; var after = 0
                var letters = 0; var wrongLetters = 0; val ns = ArrayList<Long>(); val spaceNs = ArrayList<Long>()
                val out = File("build/live-$lang-${if (clean) "clean" else "taps"}-${if (live) "on" else "off"}.txt").printWriter()
                for (f in lines) {
                    val ref = f[2]
                    val keys = if (clean) ref.trim().filter { it != '\'' && it != '’' }.map { c -> if (c.lowercaseChar() in centres) c else
                        Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0] }.joinToString("") + " " else f[3]
                    val taps = if (clean) emptyList() else f[4].trim().split(' ').map { p -> p.split(',').let { KeyPoint(it[0].toDouble(), it[1].toDouble()) } }
                    if (!clean && taps.size != keys.length) continue
                    val meant = words(ref)
                    val word = TypingWord(decoder, true)
                    var text = ""; val shown = ArrayList<String>()
                    for ((i, k) in keys.withIndex()) {
                        if (k.lowercaseChar() in centres) {
                            val p = if (clean) centres.getValue(k.lowercaseChar()) else taps[i]
                            if (word.token.isEmpty()) word.reset(text)
                            val c = word.likelierKey(k, near(k, p.x, p.y), centres.keys)
                            word.live = live
                            t = System.nanoTime(); word.letter(c.toString(), p.x, p.y, grid); ns += System.nanoTime() - t
                            val m = shown.size
                            if (m < meant.size) { letters++; if (!plain(meant[m]).startsWith(plain(word.token))) wrongLetters++ }
                        } else {
                            shown += word.token
                            t = System.nanoTime()
                            val fix = if (k == ' ') word.finish(' ', if (clean) KeyPoint(184.0, 234.5) else taps[i], grid) else null
                            spaceNs += System.nanoTime() - t
                            val full = text + word.token
                            text = (if (fix == null) full else full.dropLast(fix.original.length) + fix.replacement) + k
                            word.reset()
                        }
                    }
                    total += meant.size
                    // Before the space, letters alone: apostrophes, accents and capitals go in at space.
                    before += edits(meant.map(::plain), shown.map(::plain))
                    val wrong = edits(meant, words(text)); after += wrong
                    if (wrong > 0) out.println("$ref\t${shown.joinToString(" ")}\t${text.trim()}")
                }
                out.close(); ns.sort(); spaceNs.sort()
                println("LIVE $lang ${if (clean) "clean" else "taps "} ${if (live) "on " else "off"} words $total  before %.2f%%  after %.2f%% (%d)  letters wrong %.2f%%  letter p50 %.3f p95 %.3f max %.1f ms  space p50 %.2f p95 %.2f ms  odds %.0f ms".format(
                    100.0 * before / total, 100.0 * after / total, after, 100.0 * wrongLetters / letters, ns[ns.size / 2] / 1e6, ns[ns.size * 95 / 100] / 1e6, ns.last() / 1e6,
                    spaceNs[spaceNs.size / 2] / 1e6, spaceNs[spaceNs.size * 95 / 100] / 1e6, prepared))
            }
        }
    }
}
