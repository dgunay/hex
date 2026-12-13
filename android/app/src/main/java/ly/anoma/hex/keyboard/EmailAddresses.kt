package ly.anoma.hex.keyboard

import ly.anoma.hex.feedback.FeedbackDraft

/** Labs › Keyboard › Your email addresses: addresses saved in Hex's settings that the strip offers in a field the app
 * marks as an email address's. Rules only, without Android: what can be saved, and what the strip offers for the text
 * before the cursor. The addresses stay on the phone, in the order they were added. */
internal object EmailAddresses {
    const val LIMIT = 20
    const val MAX_LENGTH = 254

    enum class Problem { Blank, NotAnAddress, Duplicate, Full }

    fun cleaned(address: String) = address.trim()

    /** Why [address] can't join [list], or null when it can. Addresses compare without regard to case. */
    fun problem(address: String, list: List<String>): Problem? = when {
        address.isBlank() -> Problem.Blank
        address.length > MAX_LENGTH || address.any { it.isWhitespace() } || !FeedbackDraft.looksLikeEmail(address) ->
            Problem.NotAnAddress
        list.any { it.equals(address, ignoreCase = true) } -> Problem.Duplicate
        list.size >= LIMIT -> Problem.Full
        else -> null
    }

    fun removed(list: List<String>, index: Int) = list.filterIndexed { i, _ -> i != index }

    /** The address being typed: what follows the last space, comma or semicolon before the cursor (a To field's list). */
    fun token(before: String): String = before.takeLastWhile { !it.isWhitespace() && it != ',' && it != ';' }

    /** The saved addresses that [token] starts (all of them for nothing typed yet), in the saved order, without one
     * already typed in full. */
    fun matches(token: String, list: List<String>): List<String> =
        list.filter { it.startsWith(token, ignoreCase = true) && !it.equals(token, ignoreCase = true) }

    /** One address a line, as saved; a line that couldn't be saved now is dropped. */
    fun encode(list: List<String>): String = list.joinToString("\n")
    fun decode(saved: String?): List<String> {
        val list = mutableListOf<String>()
        for (line in saved.orEmpty().split('\n')) { val a = cleaned(line); if (problem(a, list) == null) list += a }
        return list
    }
}
