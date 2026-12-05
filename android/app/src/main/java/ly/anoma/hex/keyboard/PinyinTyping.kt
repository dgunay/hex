package ly.anoma.hex.keyboard

import android.os.Handler
import java.io.BufferedReader
import java.util.concurrent.Executor
import ly.anoma.hex.pinyin.PinyinComposer
import ly.anoma.hex.pinyin.PinyinDictionary

/** Labs › Keyboard › Pinyin while the keyboard types it: the letter keys build pinyin in the strip ([PinyinComposer]),
 * nothing reaches the field until a candidate is picked, and after a pick the strip offers what often follows it.
 * [KeyboardEngine] hands it the keys first and does the rest itself when a call returns false. The word list is read
 * once, off the main thread; letters typed before it is in wait in the strip as typed. */
internal class PinyinTyping(
    private val target: KeyboardTextTarget,
    private val traditional: () -> Boolean,
    private val open: () -> BufferedReader,
    private val background: Executor,
    private val main: Handler?,
    private val surface: () -> KeyboardSurface?,
) {
    private companion object {
        @Volatile var shared: PinyinDictionary? = null
        @Volatile var loading = false
    }
    private var composer: PinyinComposer? = shared?.let { PinyinComposer(it, traditional) }
    // Letters typed before the word list was in, put into the composer once it is.
    private val early = StringBuilder()
    private var shown: List<PinyinComposer.Candidate> = emptyList()
    private var following: List<String> = emptyList()

    /** Letters are waiting for a pick. */
    val composing get() = early.isNotEmpty() || composer?.composing == true
    /** The strip shows pinyin's line: letters, or what may follow a pick. */
    val showing get() = composing || following.isNotEmpty()

    /** Starts reading the word list, if it isn't in yet. */
    fun prepare() {
        if (shared != null || loading) return
        loading = true
        background.execute {
            val read = try { open().use(PinyinDictionary::read) } catch (_: Exception) { null }
            shared = read; loading = false
            main?.post { arrived() }
        }
    }
    private fun arrived() {
        val d = shared ?: return
        if (composer == null) composer = PinyinComposer(d, traditional)
        if (early.isNotEmpty()) { early.forEach { composer!!.add(it) }; early.setLength(0); show() }
    }

    fun letter(c: Char) {
        following = emptyList()
        val k = composer
        if (k == null) { prepare(); if (early.length < PinyinComposer.MAX_LETTERS && c.lowercaseChar() in 'a'..'z') early.append(c.lowercaseChar()) }
        else k.add(c)
        show()
    }

    /** A candidate in the strip or ▾'s grid, by its index. */
    fun pick(index: Int) {
        val k = composer
        if (composing && k != null) {
            val c = shown.getOrNull(index) ?: return
            if (!target.commit(c.text)) { clear(); return }
            if (k.pick(c)) follow() else show()
            return
        }
        val next = following.getOrNull(index) ?: return
        if (target.commit(next)) follow() else clear()
    }

    /** Space: picks the first candidate. False when nothing is being typed, so the space goes in. */
    fun space(): Boolean {
        if (!composing) { hideFollowing(); return false }
        if (composer == null) { commitTyped(); return true }
        pick(0)
        return true
    }

    /** A mark, digit or anything else that isn't a letter: what is being typed goes in first, each part as its first
     * candidate, so "nihao" then "，" types 你好，. */
    fun finish() {
        hideFollowing()
        val k = composer
        if (k == null) { if (early.isNotEmpty()) commitTyped(); return }
        var guard = PinyinComposer.MAX_LETTERS
        while (k.composing && guard-- > 0) {
            val c = k.candidates().first()
            if (!target.commit(c.text)) break
            k.pick(c)
        }
        clear()
    }

    /** Return: the letters go in as typed. False when nothing is being typed. */
    fun enter(): Boolean {
        if (!composing) { hideFollowing(); return false }
        commitTyped()
        return true
    }

    /** Delete: takes a letter, or a pick just made back into pinyin. False when there is nothing of pinyin's to take,
     * so the field's text is deleted as usual. */
    fun delete(): Boolean {
        if (early.isNotEmpty()) { early.setLength(early.length - 1); show(); return true }
        val k = composer
        if (k == null || !k.composing && following.isEmpty()) return false
        if (!k.composing) { hideFollowing(); return false }
        when (val r = k.removeLast()) {
            is PinyinComposer.Removed.Pick -> target.deleteBefore(r.text.length)
            PinyinComposer.Removed.Letter, PinyinComposer.Removed.Nothing -> Unit
        }
        show()
        return true
    }

    /** Delete held for words: every letter at once. The letters taken, or 0 when nothing was being typed. */
    fun deleteAll(): Int {
        val n = early.length + (composer?.typed?.length ?: 0)
        if (n == 0) return 0
        clear()
        return n
    }

    /** Another field, the keys hidden, or pinyin switched off: anything being typed is dropped. */
    fun clear() {
        early.setLength(0); composer?.clear(); shown = emptyList(); following = emptyList()
        surface()?.pinyin(null)
    }

    private fun commitTyped() {
        val typed = early.toString() + (composer?.typed ?: "")
        if (typed.isNotEmpty()) target.commit(typed)
        clear()
    }

    private fun hideFollowing() {
        if (following.isEmpty()) return
        following = emptyList(); surface()?.pinyin(null)
    }

    /** After a pick has taken the last letters: what often follows the characters before the cursor. */
    private fun follow() {
        composer?.clear(); shown = emptyList()
        following = composer?.following(target.before(4).orEmpty()) ?: emptyList()
        surface()?.pinyin(if (following.isEmpty()) null else PinyinShown("", following))
    }

    private fun show() {
        val k = composer
        if (k == null) {
            val typed = early.toString()
            shown = emptyList()
            surface()?.pinyin(if (typed.isEmpty()) null else PinyinShown(typed, listOf(typed)))
            return
        }
        if (!k.composing) { clear(); return }
        shown = k.candidates()
        surface()?.pinyin(PinyinShown(k.spelled(), shown.map { it.text }))
    }
}
