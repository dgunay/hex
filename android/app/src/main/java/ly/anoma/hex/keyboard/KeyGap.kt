package ly.anoma.hex.keyboard

/** Labs › Keyboard › Middle gap: on a wide screen (an unfolded foldable, a tablet, a phone turned) the keys part a
 * little down the middle, so thumbs reach the inner keys (T, G, B on the left, Y, H, N on the right), and it is still
 * one keyboard: a swipe crosses the gap, and a tap in it types the nearer key. The space bar spans it. Off is the
 * keyboard as always. With Labs › Keyboard › Keyboard width the gap is added beside the chosen width, so the keys keep
 * their size; at the whole width they make room for it. A screen narrower than [KeyboardWidth.WIDE] dp has no gap.
 * Saved by [key]. */
internal enum class KeyGap(val key: String, val dp: Float) {
    Off("off", 0f),
    Small("small", 16f),
    Medium("medium", 32f),
    Large("large", 48f);

    /** The gap in px on a screen [screenWidthDp] wide, or 0 when it is too narrow. */
    fun px(screenWidthDp: Int, density: Float): Float =
        if (this == Off || screenWidthDp < KeyboardWidth.WIDE) 0f else dp * density

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Off

        /** Where a row of [cells] parts: its middle. A key whose centre is past it moves over by the gap; one
         * reaching well past it on both sides (the space bar) stretches across. Keys centred on it (G and V on a
         * QWERTY's 9- and 7-letter rows) stay on the left, so Gboard's split lines hold: T|Y, G|H, V|B. */
        fun shifts(start: Float, width: Float, cells: Float): Boolean =
            !spans(start, width, cells) && start + width / 2 > cells / 2 + 0.01f
        fun spans(start: Float, width: Float, cells: Float): Boolean =
            start < cells / 2 - 0.5f && start + width > cells / 2 + 0.5f
    }
}
