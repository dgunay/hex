package ly.anoma.hex.keyboard

import ly.anoma.hex.typing.KeyGrid
import ly.anoma.hex.typing.Suggestion

/** What the engine shows: the keys' page and the strip's slots. */
internal interface KeyboardSurface {
    fun showPage(page: KeyboardPage)
    /** The strip, in the typing model's order: what was typed first when it shows, then the fix or the
     * likeliest word, then the rest. Next words after a space are [Suggestion.Kind.Next]. */
    fun suggestions(slots: List<Suggestion>) = Suggestion.place(slots).let { shown(it, Suggestion.more(slots, it)) }
    /** The strip's slots as shown, left to right ([Suggestion.SLOTS], null for an empty one). */
    /** [more]: the words past the slots (Labs › Keyboard › More suggestions), a scroll away; [keepScroll] leaves the
     * strip scrolled where it was, the same word's next strip. */
    fun shown(slots: List<Suggestion?>, more: List<Suggestion> = emptyList(), keepScroll: Boolean = false)
    /** Labs › Keyboard › Pinyin: its line in the strip's place (pinyin being typed, or what may follow a pick), or none. */
    fun pinyin(shown: PinyinShown?) {}
    /** Offer Undo dictation, or stop offering it. */
    fun undoDictation(shown: Boolean)
    /** The strip's tools changed (Labs › Keyboard › Keyboard tools): Undo follows the last autocorrection. */
    fun toolsChanged() {}
    /** [count] keys were typed, never which: Labs › Keyboard › Typing heat. Delete doesn't count. */
    fun keyed(count: Int = 1) {}
    /** The letter keys' centres, for reading a word you went back to (Keyboard › Fix earlier words). */
    fun keyGrid(): KeyGrid? = null
}
