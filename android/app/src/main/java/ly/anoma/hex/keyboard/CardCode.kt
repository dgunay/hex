package ly.anoma.hex.keyboard

import android.text.InputType

/** Labs › Keyboard › Number pad for card codes: a text field whose hint or label names a card's security code (a web
 * checkout's CVV box, which asks for plain text) opens on the symbol page's number pad, as Gboard's ?123 › 1234 shows
 * it. It is a guess, so that pad keeps its ABC key: one tap gives the letters back. A field that asks for a number
 * already gets the number pad; an email or web address field is never a card code. */
internal object CardCode {
    private val names = Regex(
        """\b(cvv2?|cvc2?|csc|cvn|cid|security\s*code|card\s*code|verification\s*(code|number|value))\b""",
        RegexOption.IGNORE_CASE)

    fun asks(inputType: Int, hint: CharSequence?, label: CharSequence?): Boolean {
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        if (variation in setOf(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_URI)) return false
        return listOfNotNull(hint, label).any { names.containsMatchIn(it) }
    }
}
