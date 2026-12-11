package ly.anoma.hex.keyboard

import ly.anoma.hex.speech.DictationFixes

/** Labs › Keyboard › Macros: a text saved to paste whole from the strip or the Hex menu, with an optional short name. */
internal data class Macro(val name: String, val text: String) {
    /** What the lists show first: the name, or without one the text's first line. */
    val label: String get() = name.ifBlank { ClipboardRules.preview(text).substringBefore('\n') }
}

/** Macros' rules, without Android: what can be saved, and the list's order as the person arranges it. Plain text only;
 * a macro is pasted exactly as saved, its line breaks included. */
internal object Macros {
    const val LIMIT = 100
    const val MAX_NAME = 60
    const val MAX_LENGTH = ClipboardRules.MAX_LENGTH

    enum class Problem { Blank, TooLong, Duplicate, Full }

    /** The name loses the spaces around it; the text is kept as typed. */
    fun cleaned(name: String, text: String) = Macro(name.trim().replace(Regex("\\s+"), " "), text)

    /** Why [macro] can't go in [list] (in place of the one at [editing], when editing), or null when it can. */
    fun problem(macro: Macro, list: List<Macro>, editing: Int? = null): Problem? = when {
        macro.text.isBlank() -> Problem.Blank
        macro.text.length > MAX_LENGTH || macro.name.length > MAX_NAME -> Problem.TooLong
        list.withIndex().any { (i, m) -> i != editing && m.text == macro.text } -> Problem.Duplicate
        editing == null && list.size >= LIMIT -> Problem.Full
        else -> null
    }

    fun saved(list: List<Macro>, macro: Macro, editing: Int? = null): List<Macro> =
        if (editing != null && editing in list.indices) list.mapIndexed { i, m -> if (i == editing) macro else m } else list + macro
    fun removed(list: List<Macro>, index: Int) = list.filterIndexed { i, _ -> i != index }
    /** The macro at [index] one place nearer the top; the first stays where it is. */
    fun movedUp(list: List<Macro>, index: Int): List<Macro> {
        if (index !in 1..list.lastIndex) return list
        return list.toMutableList().apply { add(index - 1, removeAt(index)) }
    }

    /** Clipboard history's Save as macro: a kept text the list doesn't have yet joins its end, unnamed. */
    fun fromClip(list: List<Macro>, text: String): List<Macro> {
        val macro = Macro("", text)
        return if (problem(macro, list) == null) list + macro else list
    }
    fun has(list: List<Macro>, text: String) = list.any { it.text == text }

    /** One macro a line, its name and text escaped and split by a tab, as Word replacements are saved. */
    fun encode(list: List<Macro>): String =
        list.joinToString("\n") { DictationFixes.escape(it.name) + "\t" + DictationFixes.escape(it.text) }

    /** A saved list, without any entry that couldn't be saved now (blank, too long, a repeat, past the limit). */
    fun decode(saved: String?): List<Macro> {
        val list = mutableListOf<Macro>()
        for (line in saved.orEmpty().split('\n')) {
            val fields = line.split('\t')
            if (fields.size != 2) continue
            val macro = Macro(DictationFixes.unescape(fields[0]), DictationFixes.unescape(fields[1]))
            if (problem(macro, list) == null) list += macro
        }
        return list
    }
}
