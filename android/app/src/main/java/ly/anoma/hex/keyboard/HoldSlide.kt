package ly.anoma.hex.keyboard

/** Labs › Keyboard › Slide to cancel: a held Hex key slid towards the other end of the keyboard (left, or right with the
 * Hex key on the left) and let go there discards the dictation; let go anywhere short of that, or slid back, finishes it. */
internal object HoldSlide {
    /** Sliding back past this share of the way takes the cancel back: short of 1, so a thumb resting at the end doesn't
     * flicker between the two. */
    const val KEEP = 0.8f
    /** How far the finger slides to cancel, in dp: well past the drift of a thumb held still while talking. */
    const val CANCEL_DP = 88f

    /** How far along the way to cancelling a finger is that has moved [dx] px since the press, 0 to 1. A slide the other
     * way, and any up or down, counts for nothing. */
    fun progress(dx: Float, hexKeyLeft: Boolean, density: Float): Float =
        ((if (hexKeyLeft) dx else -dx) / (CANCEL_DP * density)).coerceIn(0f, 1f)

    /** Whether letting go at [progress] cancels, given whether it would have until now ([armed]). */
    fun cancels(progress: Float, armed: Boolean) = progress >= if (armed) KEEP else 1f
}
