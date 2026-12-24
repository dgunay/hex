package ly.anoma.hex.typing

import java.util.Locale

/** What a space or closing mark does to the text before the cursor: [original], which that text
 * ends with, becomes [replacement]; the space or mark goes in after it. [original] may hold the
 * word before too ("well se" ... "well see" -> "we'll see").
 * [typed] is what the keys typed for [original], which Labs › Keyboard › Words fix themselves as you type may have changed
 * already as it was typed: what taking the correction back restores. */
internal data class Correction(val original: String, val replacement: String, val typed: String = original)

/** One slot of the suggestion strip. [Kind.Typed] keeps what was typed as typed; [Kind.Fix] is what
 * space will put in its place (shown highlighted); [Kind.Word] a completion or another reading;
 * [Kind.Next] a word that may follow, offered after a space; [Kind.Emoji] the word's own emoji
 * (Labs › Keyboard › Emoji suggestions), kept in the last slot; [Kind.SaveEmail] an address typed in an email field
 * that a tap saves (Labs › Keyboard › Your email addresses), shown as "Save …". */
internal data class Suggestion(val text: String, val kind: Kind) {
    enum class Kind { Typed, Fix, Word, Next, Emoji, SaveEmail }

    companion object {
        /** The strip shows three slots. */
        const val SLOTS = 3
        /** [slots] with [emoji] appended, dropping the least likely word to make room. A null
         * [emoji] leaves [slots] exactly as they were. */
        fun withEmoji(slots: List<Suggestion>, emoji: String?): List<Suggestion> =
            if (emoji == null) slots else slots.take(SLOTS - 1) + Suggestion(emoji, Kind.Emoji) + slots.drop(SLOTS - 1)

        /** The words after [shown]'s, for the strip's scroll: [slots]' own, in their order. */
        fun more(slots: List<Suggestion>, shown: List<Suggestion?>): List<Suggestion> {
            val taken = shown.mapNotNull { it?.text }.toSet()
            return slots.filter { it.kind != Kind.Emoji && it.kind != Kind.Typed && it.text !in taken }
        }

        /** The strip's [SLOTS] slots in display order. With a [Kind.Typed] slot they show as given,
         * except that the emoji is padded into the last slot (so `[Typed]` plus an emoji leaves the
         * middle empty rather than putting it there). Without one, the likeliest word takes the
         * middle and the next the left, as Gboard and iPhone place them; the emoji keeps the last. */
        fun place(slots: List<Suggestion>): List<Suggestion?> {
            val shown = arrayOfNulls<Suggestion>(SLOTS)
            val emoji = slots.firstOrNull { it.kind == Kind.Emoji }
            val words = slots.filter { it.kind != Kind.Emoji }
            if (slots.any { it.kind == Kind.Typed }) {
                words.take(if (emoji == null) SLOTS else SLOTS - 1).forEachIndexed { i, slot -> shown[i] = slot }
            } else {
                shown[1] = words.getOrNull(0); shown[0] = words.getOrNull(1)
                shown[2] = words.getOrNull(2)
            }
            if (emoji != null) shown[2] = emoji
            return shown.toList()
        }
    }
}

/** The current word, and the one a space just finished while the next is typed. Both the keyboard
 * and replay feed the real tap at each letter. */
internal class TypingWord(val decoder: SpatialDecoder, val spatial: Boolean) {
    private val model = decoder.model
    var token = ""
        private set
    private var previous = -1
    private var literalOnly = false
    private val taps = ArrayList<SpatialDecoder.Tap>()
    // The same taps read on the drawn keys. Labs › Keyboard › Adaptive touch reads [taps] on your own centres once it
    // has them ([personalized]); these decide which of its corrections space may make, and every join.
    private val drawn = ArrayList<SpatialDecoder.Tap>()
    private var personalized = false
    // Where each of [drawn] landed, on [pointGrid] (the drawn keys), and how loosely it was read: Labs › Keyboard › Whole
    // word one key off reads them again moved by one key.
    private val points = ArrayList<KeyPoint>()
    private val loosening = ArrayList<Double>()
    private var pointGrid: KeyGrid? = null
    // How fast each of [taps] came (FastTaps.fast), while Labs › Keyboard › Looser fast taps is on.
    private val speeds = ArrayList<Double>()
    private var decision: SpatialDecoder.Decision? = null
    /** Labs › Keyboard › Words fix themselves as you type, for this word: the keyboard says for each letter. [token] is
     * then what the field shows, the likeliest reading of the taps so far, and [typed] what the keys typed. */
    var live = false
    /** A reading of these letters you turned down, which isn't shown again: what was typed, and the reading. */
    var liveBlocked: (String, String) -> Boolean = { _, _ -> false }
    private var reader: LiveWordDecoder? = null
    private var keyed: String? = null
    // Delete or an apostrophe went into a word this changed: the rest of it types as it is.
    private var livePaused = false
    private var liveKeys: Pair<KeyGrid, LiveWordDecoder.Keyboard>? = null
    /** What the keys typed, where the field shows another reading of it ([live]); else [token]. */
    val typed get() = keyed ?: token
    /** Whether the field shows something else than the keys typed. */
    val changed get() = keyed != null && keyed != token
    // Labs › Keyboard › Neural autocorrect's completions: the word typed so far (lowercase) and its completions, most
    // likely in the sentence first, once the model has read them; and the word they were last asked for.
    private var ranked: Pair<String, List<String>>? = null
    private var asked: String? = null
    // The same for the next word after a space: the text before it and the words likeliest there, once read.
    private var rankedNext: Pair<String, List<String>>? = null
    private var askedNext: String? = null
    // The text before the word, the word before it (lowercase, null after punctuation) and
    // whether the word starts a sentence.
    private var before = ""
    private var previousText: String? = null
    private var sentenceStart = true
    /** The word a space finished, as it reads and as typed, with its taps and its space tap, while the
     * next word may still revise or join it; [anchor] is the text before the cursor right after its space. */
    private class Finished(val text: String, val typed: String, val taps: List<SpatialDecoder.Tap>?,
                           val space: SpatialDecoder.Tap?, val reach: Double, val anchor: String)
    private var pending: Finished? = null
    private var finished: Finished? = null
    var suggestSwearWords = false
        set(value) {
            if (value != field) { field = value; decision = null }
        }
    /** Labs › Keyboard › Letters over the space bar as spaces (#3233): several bottom-row taps over the space bar in one
     * word, and one ending it, read as the spaces the thumb missed. */
    var letterSpaces = false
        set(value) {
            if (value != field) { field = value; decision = null }
        }
    /** Labs › Keyboard › Whole word one key off (#3378): a spelling no dictionary knows is also read with all its taps
     * moved by one key ([ShiftedHand]). */
    var shiftedWords = false
        set(value) {
            if (value != field) { field = value; decision = null }
        }
    /** Settings › Keyboard › Auto-capitalisation (iOS AutocorrectEngine.addsCapitals). Off, nothing adds a
     * capital you didn't type: "i" stays "i", "monday" "monday", German nouns as typed, the strip and its
     * predictions lowercase; your own words and shortcuts keep theirs. */
    var addsCapitals = true
    /** English's word list standing in for a dictation language with no layout or typing model of its own
     * (Nederlands, Polski, Русский): the keys' geometry and your personal dictionary still work,
     * but the model's completions, next words, autocorrection, tap correction and emoji keywords are English's
     * and stay off. */
    var standIn = false
    /** Labs › Keyboard › Adaptive touch while it is on: taps are read on your own key centres once it has them. */
    var adaptive: AdaptiveTouch? = null
    /** Labs › Keyboard › Looser fast taps while it is on: a fast tap is read with a wider spread. Null reads every tap
     * as always. */
    var fastTaps: FastTaps? = null
    /** How fast the word's taps came on average (0…1), while Looser fast taps is on; 0 without taps. */
    val speed get() = if (speeds.isEmpty()) 0.0 else speeds.average()
    /** Labs › Keyboard › Hardware keyboard: the letters came from a physical keyboard, so there are no taps to read and
     * space corrects the spelling alone ([HardwareFixes]). */
    private var physical = false
    /** What [HardwareFixes] last read for [token], once per word: the strip and space ask again and again. */
    private var physicalFix: Pair<String, String?>? = null
    /** Starts a word after `before`. The word a space just finished stays revisable only when
     * `before` is still the text it left; an empty `before` keeps it for the next call. */
    fun reset(before: String = "") {
        token = ""; taps.clear(); drawn.clear(); points.clear(); loosening.clear(); speeds.clear(); personalized = false; decision = null; literalOnly = false
        reader = null; keyed = null; livePaused = false
        physical = false; physicalFix = null
        this.before = before
        previousText = previousWord(before).takeIf { it.isNotEmpty() }
        previous = model.context(previousText.orEmpty())
        sentenceStart = startsSentence(before)
        finished = null
        if (before.isEmpty()) return
        finished = pending?.takeIf { sameText(before, it.anchor) }
        pending = null
    }
    fun restored(text: String, before: String) { reset(before); explicit(text) } // No taps: space keeps the undone spelling.

    /**
     * Other words for [text], a word you went back to (Keyboard › Fix earlier words): its letters as taps on their
     * keys' centres in [grid], read by the decoder with [before] and the word after it ([next]) as context. Up to
     * [REVISIT_WORDS] words, likeliest first, never [text] itself, cased as it is. The word as it stands must not be
     * much likelier than an offer: "the" in "on the table" offers nothing, "by" in "to by a car" offers "buy".
     * Leaves this word reset; a separate instance from the word being typed.
     */
    fun revisit(text: String, before: String, next: String?, grid: KeyGrid): List<String> =
        revisitPool(text, before, next, grid).filter { it.offered && !it.stands }.take(REVISIT_WORDS).map { it.text }

    /** A word [revisitPool] found for a word you went back to: as shown, its taps' cost alone ([spatial]), and whether
     * the word pairs offer it ([revisit]'s margin). */
    data class Revisited(val text: String, val spatial: Double, val offered: Boolean, val stands: Boolean = false)

    /** [revisit]'s words and more ([NEURAL_REVISIT] within [NEURAL_REVISIT_MARGIN], the word pairs' order), for Neural
     * autocorrect to rank by the whole sentence ([revisitOrder]), after the word as it stands ([Revisited.stands]) when
     * the decoder reads it. Leaves this word reset. */
    fun revisitPool(text: String, before: String, next: String?, grid: KeyGrid): List<Revisited> {
        reset(before)
        val key = lookup(text.lowercase())
        if (text.length !in 1..MAX_LENGTH || standIn || protected(text)) return emptyList()
        val taps = key.map { c -> grid.centres[c]?.let { decoder.score(grid, it.x, it.y) } ?: return emptyList() }
        val nextIndex = next?.let { model.index(lookup(it.lowercase())) } ?: -1
        val readings = decoder.revisit(key, taps, previous, nextIndex, suggestSwearWords)
        // The word as it stands: the model's own score, or an unknown word's cost when it has none.
        val own = readings.firstOrNull { it.text == key }?.cost ?: Double.POSITIVE_INFINITY
        val out = ArrayList<Revisited>(NEURAL_REVISIT + 1)
        readings.firstOrNull { it.text == key }?.let { out.add(Revisited(text, it.cost - it.lm, offered = false, stands = true)) }
        for (r in readings) {
            if (out.count { !it.stands } == NEURAL_REVISIT) break
            if (r.text == key || r.cost > own + NEURAL_REVISIT_MARGIN || blocked(r.text)) continue
            val shown = if (decoder.personal?.owns(r.text) == true) r.text else matchCase(text, displayed(r.text))
            if (out.none { !it.stands && it.text.equals(shown, ignoreCase = true) }) out.add(Revisited(shown, r.cost - r.lm, r.cost <= own + REVISIT_MARGIN))
        }
        reset()
        return out
    }
    private fun protected(text: String) = text.drop(1).any { it.isUpperCase() } ||
        (model.language == "en" && text.lowercase() in shorthand)
    /** Up to three words for the strip between words (iOS #2125): at a sentence's start three common
     * first words, after a comma or other mid-sentence mark words that start a clause, after a word
     * the likeliest next words from the word pairs with the language's commonest words filling the
     * rest; nothing after a handle, path, number or a second space, or before a space is typed.
     * `before` is the text before the cursor; a bare word counts as one just finished. Capitalised
     * as shift would be, by default at a sentence's start. */
    fun predictions(before: String, capitalize: Boolean? = null): List<String> {
        if (standIn) return emptyList()
        val text = if (endsBareWord(before)) "$before " else before
        val words = when {
            startsSentence(text) -> sentenceStarters[model.language]
            !text.last().isWhitespace() -> return emptyList()
            text.dropLast(1).lastOrNull()?.let { it in midSentenceMarks } == true -> clauseStarters[model.language]
            else -> {
                val finished = currentToken(text.dropLast(1)) ?: return emptyList()
                val previous = lookup(finished.lowercase())
                val index = model.context(previous)
                // Labs › Keyboard › Neural autocorrect: once the model has read them, the words likeliest after the
                // whole sentence go first ("pick up my": "kids", where the pairs read only "my").
                rankedNext?.takeIf { it.first == text }?.second ?: nextPool(previous, index, NEXT_WORDS)
            }
        }.orEmpty()
        val upper = addsCapitals && (capitalize ?: startsSentence(text))
        val out = ArrayList<String>(NEXT_WORDS)
        for (w in words) {
            val shown = if (upper) w.replaceFirstChar { it.uppercase() } else if (addsCapitals) displayed(w) else w.lowercase()
            if (out.none { it.equals(shown, ignoreCase = true) }) out.add(shown)
            if (out.size == NEXT_WORDS) break
        }
        return out
    }

    // A model word as the strip shows it: English "i" and its contractions with their capital, own
    // spellings ("ChatGPT", "iPhone"), and a name the books nearly always capitalise ("monday" -> "Monday").
    private fun displayed(word: String): String = modelCased(word, allowDeterminer = false) ?: word

    // An Italian or French elision typed without its apostrophe, joined back up ("laltro" ->
    // "l'altro", "dellanno" -> "dell'anno", "lheure" -> "l'heure"), or null. The longest elision the
    // language has whose remainder is a reasonably common word of its own of two letters or more
    // ("dellanno" gives "dell'anno", never "d'ellanno"); a spelling only the books have as typed is
    // read as an elision only when the word after it is much likelier than it. A word of the model's
    // own word list, and your own words, are no elision ("lago", "della"). The straight apostrophe is
    // the strip's spelling, as suggestOnly's contractions are: shown() and smartWord (KeyboardEngine)
    // make it ’ when Labs › Keyboard › Smart quotes is on. A suggestion only, like those: space never
    // applies it.
    private fun elided(word: String): String? {
        val elisions = ELISIONS[model.language] ?: return null
        if (model.index(word) >= 0 || (decoder.personal?.index(word) ?: -1) >= 0) return null
        // What the books charge for the spelling as typed, in nats, or null when they have no such word.
        val typed = model.validCost(word)
        for (cut in word.length - 2 downTo 1) {
            val prefix = word.substring(0, cut)
            if (prefix !in elisions) continue
            val rest = word.substring(cut)
            if (!elidesInto(model.language, rest)) continue
            if (truncated("$prefix'$rest")) continue
            val index = model.index(rest)
            if (index < 0 || model.frequencyCost(index) > ELISION_REST_COST) continue
            // "laltro" and "lanno" are the books' run-together spellings too, so a known spelling alone
            // can't rule the elision out: the word after it must be much likelier than it is
            // ("allodio" -> "all'odio" and "noh" -> "n'oh" are not that much likelier).
            if (typed != null && typed - model.unigramCost(index) < ELISION_MARGIN) continue
            // A listed slur or swear stays out of an elision too (your own words are yours to offer).
            if (model.neverSuggest.blocks(rest, suggestSwearWords, -1) && decoder.personal?.owns(rest) != true) continue
            return prefix + "'" + rest
        }
        return null
    }
    // Whether [word] is an Italian truncation written as an elision ("un'anno", "un'altro", "buon'anno"):
    // "un", "nessun" and "buon" take no apostrophe before a masculine word ("un anno"). An elided spelling
    // counts only where the model has it, and is dropped when the two words apart, as a stored pair, are
    // TRUNCATION_MARGIN nats cheaper than it: "un'altro" 13.6 against "un" + "altro" 8.4. A word of either
    // gender stays ("un'importante" 12.0 against 11.25, "un'ulteriore" 11.25 against 10.75), as do "un'ora",
    // "un'idea" and "nessun'altra", with no masculine pair. Your own words are yours.
    private fun truncated(word: String): Boolean {
        val lower = word.lowercase(Locale.ROOT)
        val cut = lower.indexOf('\'')
        if (cut <= 0 || lower.substring(0, cut) !in TRUNCATIONS[model.language].orEmpty()) return false
        if (decoder.personal?.owns(word) == true) return false
        val elided = model.index(lower)
        if (elided < 0) return true
        val prefix = model.index(lower.substring(0, cut))
        val pair = model.pairCost(prefix, model.index(lower.substring(cut + 1)))
        return pair >= 0 && model.unigramCost(prefix) + pair + TRUNCATION_MARGIN < model.unigramCost(elided)
    }
    // Whether an elision runs into [rest]: a vowel, accents and ligatures included ("un'altra",
    // "l'uomo", "l'heure"), and an h. Italian elides the h of the avere forms alone (l'ho, l'hai,
    // l'ha, l'hanno), never another ("l'hotel" is no elision); French elides h generally ("l'homme").
    private fun elidesInto(language: String, rest: String): Boolean {
        val c = rest[0].lowercaseChar()
        if (c in "aeiouàèéìíîòóùúâêëïôûüÿœæ") return true
        return c == 'h' && (language != "it" || rest in ITALIAN_AVERE)
    }

    /** The strip while a word is typed (iOS AutocorrectEngine.suggestions): what was typed
     * ([Suggestion.Kind.Typed]), then what space will put in ([Suggestion.Kind.Fix]) or the likeliest
     * candidate, then the runner-up. An unfinished word that space leaves alone (no word yet, "th")
     * gets three candidates instead. Candidates: a suggest-only English contraction ("ill" ->
     * "I'll") or an Italian or French elision typed without its apostrophe ("laltro" -> "l'altro"),
     * the likeliest completions of a 1–3 letter word after the word before, then, for a
     * word of three letters or more, the decoder's other readings of the taps before completions by
     * frequency (after two letters the word is usually unfinished: completions first). Never what was
     * typed again. [autocorrect] off: no fix and no readings, completions only, unless [nearWords]: then what
     * space would put in and the readings are offered too, as plain words space never puts in (Keyboard ›
     * Autocorrect off, as Gboard keeps its suggestions with auto-correction off). */
    @JvmOverloads
    fun strip(autocorrect: Boolean = true, nearWords: Boolean = autocorrect, more: Int = 0): List<Suggestion> {
        if (token.length !in 1..MAX_LENGTH) return emptyList()
        val typed = Suggestion(token, Suggestion.Kind.Typed)
        // Your shortcut: what you typed and its phrase, which space puts in whatever autocorrect does.
        decoder.personal?.shortcut(lookup(token))?.let { return listOf(typed, Suggestion(it, Suggestion.Kind.Fix)) }
        val fix = if (autocorrect && !standIn) replacement() else null
        val near = if (!autocorrect && nearWords && !standIn) replacement() else null
        val pool = ArrayList<String>(4)
        val lower = lookup(token.lowercase())
        // An ALL CAPS word (caps lock, emphasis) is never corrected by space, so an acronym stays, but the strip still
        // offers the taps' readings in capitals beside it ("SOMSONE": "SOMEONE"). Your shorthand ("API") offers none.
        val capsReadings = token.length >= 2 && token.all { it.isUpperCase() } && !(model.language == "en" && lower in shorthand)
        val showTyped = standIn || fix != null || near != null || blocked(token) || knows(lower) || (capsReadings && nearWords)
        // [more]: words past the strip's slots, for its scroll, in the same order.
        val size = (if (showTyped) 2 else 3) + more
        val lowered = !addsCapitals && token.none { it.isUpperCase() }
        fun add(word: String) {
            val s = if (lowered && decoder.personal?.owns(word) != true) word.lowercase() else word
            if (pool.size < size && !s.equals(token, ignoreCase = true) && pool.none { it.equals(s, ignoreCase = true) } &&
                !blocked(s)) pool.add(s)
        }
        fix?.let { pool.add(it) }
        near?.let {
            val s = if (lowered && decoder.personal?.owns(it) != true) it.lowercase(Locale.ROOT) else it
            if (pool.size < size && s != token && pool.none { p -> p.equals(s, ignoreCase = true) } && !blocked(s)) pool.add(s)
        }
        if (nearWords && fix == null && !standIn && model.language == "en") suggestOnly[lower]?.let { add(matchCase(token, it)) }
        // An elision typed without its apostrophe ("laltro", "dellanno"): Italian and French write the
        // article against the word, so the strip offers the two joined up, as English's contractions are.
        // A whole-word decoder fix already reads the token ("diro" -> "dirò"), so the elision would only
        // be a second guess at it. A fix that splits the token must be the elision's own two words
        // ("l ho" for "l'ho", "lho"); another reading of the letters ("non c'è" for "nonce", "la e" for
        // "lae") is no elision at all.
        val elision = if (nearWords && !standIn && '\'' !in lower) elided(lower) else null
        if (elision != null && (fix == null || fix.equals(elision.replace('\'', ' '), ignoreCase = true)))
            add(matchCase(token, elision))
        // Your own word, completed once two letters match, before the dictionary's: a word you added is
        // likelier what you mean than a reading's runner-up ("zor" offers "Zorbex" beside the fix "or").
        val personalCompletions = decoder.personal?.completions(lookup(token)).orEmpty()
        if (token.length >= 2) personalCompletions.firstOrNull()?.let { add(yours(it)) }
        // Labs › Keyboard › Neural autocorrect: once the model has read them, the completions go likeliest in the
        // sentence first ("gonna" for "go" after "We were probably"), in place of the word pairs' and frequency's.
        val neural = ranked?.takeIf { it.first == before + '\u0000' + lower }?.second?.map(::shown)
        val short = neural ?: if (!standIn && token.length <= 3) model.completionsAfter(lower, previous, suggestSwearWords).map { shown(model.text(it)) } else emptyList()
        // The model's likeliest completion goes next to what space puts in, before the taps' other readings, so the
        // strip that follows the pause keeps it ("gon": "gone" for space, then "gonna").
        if (fix == null || neural != null) short.firstOrNull { s -> pool.none { it.equals(s, ignoreCase = true) } }?.let(::add)
        val readings = nearWords && !standIn && spatial && token.length >= 2 && (!protected() || capsReadings)
        fun reading(text: String) = if (decoder.personal?.owns(text) == true) yours(text) else shown(text)
        // A reading of a token typed with no apostrophe gets no wrong truncation ("unaltro" never offers "un'altro").
        fun read() { for (r in decision().readings) if ('\'' in lower || !truncated(r.text)) add(reading(r.text)) }
        if (readings && token.length >= 3) read()
        for (s in short) add(s)
        // Your own words before the rest of the dictionary's (iOS lists UILexicon terms with them).
        for (w in personalCompletions) add(yours(w))
        if (!standIn && neural == null) for (w in model.completions(lower, suggestSwearWords, previous, 3 + more)) add(shown(model.text(w)))
        if (readings && token.length < 3) read()
        if (pool.isEmpty()) return listOf(typed)
        val first = if (fix != null) Suggestion(fix, Suggestion.Kind.Fix) else Suggestion(pool[0], Suggestion.Kind.Word)
        val words = listOf(first) + pool.drop(1).map { Suggestion(it, Suggestion.Kind.Word) }
        return if (showTyped) listOf(typed) + words else words
    }

    /** Labs › Keyboard › Neural autocorrect: asks the model, without waiting, how likely each completion of the word
     * typed so far is in the sentence: the word pairs' few after the word before and the commonest, [NEURAL_COMPLETIONS]
     * in all. [post] runs its answer on the keyboard's thread, where [answered] shows the strip again; a word typed on
     * meanwhile has asked again, and the old answer is dropped. English only, as the rest of the lab. Returns where
     * the model's order is: [Rank.Ready], [Rank.Asked] (its answer on the way) or [Rank.None] (none coming). */
    fun rankCompletions(post: (() -> Unit) -> Unit, answered: () -> Unit): Rank {
        if (!modelRanks()) return Rank.None
        val neural = decoder.neural ?: return Rank.None
        val lower = lookup(token.lowercase())
        // The same letters in another sentence are another question.
        val key = before + '\u0000' + lower
        if (ranked?.first == key) return Rank.Ready
        if (asked == key) return Rank.Asked
        val words = LinkedHashSet<String>()
        if (token.length <= 3) for (w in model.completionsAfter(lower, previous, suggestSwearWords)) words += model.text(w)
        for (w in model.completions(lower, suggestSwearWords, previous, NEURAL_COMPLETIONS)) {
            if (words.size >= NEURAL_COMPLETIONS) break
            words += model.text(w)
        }
        words.removeAll { it.equals(lower, ignoreCase = true) }
        if (words.size < 2) return Rank.None
        asked = key
        // As the decoder writes a word for the model: a capital only where one was typed, so space finds them read.
        val capital = token.first().isUpperCase()
        val list = words.toList()
        val shownToModel = list.map { if (capital) it.replaceFirstChar(Char::uppercaseChar) else it }
        neural.costsLater(before, shownToModel, "completions") { costs ->
            post {
                if (asked != key) return@post
                ranked = key to list.indices.sortedBy { costs[it] }.map { list[it] }
                answered()
            }
        }
        return Rank.Asked
    }

    /** Where the model's order of a strip is ([rankCompletions], [rankPredictions]). */
    enum class Rank { None, Asked, Ready }

    /** Labs › Keyboard › Neural autocorrect is loaded and ranks this word's completions ([rankCompletions]). */
    fun modelRanks() = decoder.neural?.active == true && spatial && !standIn && model.language == "en" &&
        token.length in 1..MAX_LENGTH

    /** The next words after [previous] (its word index [index]): the word pairs' likeliest [count], then the
     * language's commonest. */
    private fun nextPool(previous: String, index: Int, count: Int): List<String> {
        val next = if (index >= 0) model.nextWords(index, suggestSwearWords, fill = false, count = count) else emptyList()
        val common = if (count > 3) model.completions("", suggestSwearWords, index, count).map { model.text(it) } else emptyList()
        return (next + commonWords[model.language].orEmpty() + common).distinctBy { it.lowercase() }.filter {
            it.lowercase() != previous && !model.neverSuggest.blocks(it.lowercase(), suggestSwearWords, index)
        }
    }

    /** Labs › Keyboard › Neural autocorrect: the words space will ask the model about, if it comes now, asked for ahead of
     * it, so space finds their costs already read and decides without waiting. The decision is made as space makes it,
     * with a scorer that only notes what it is asked and answers nothing; space asks again and gets the same costs. Only
     * the first question is known ahead: a missed space's reading, which space asks about after the model's answer,
     * still waits. Returns how long the decoder took, in ms, or null when there was nothing to ask. */
    fun prescore(): Long? {
        val neural = decoder.neural?.takeIf { it.active } ?: return null
        if (!spatial || standIn || literalOnly || model.language != "en" || token.length !in 2..MAX_LENGTH || taps.size != token.length) return null
        val started = System.nanoTime()
        val asked = ArrayList<Pair<String, List<String>>>()
        val noter = object : SpatialDecoder.NeuralScorer {
            override fun costs(context: String, words: List<String>): DoubleArray? { asked += context to words; return null }
        }
        val typed = lookup(typed.lowercase()); val capital = token.first().isUpperCase()
        decoder.decide(typed, taps, previous, suggestSwearWords, before, capital, noter, letterSpaces, shifted())
        // Adaptive touch's guard decides again on the drawn centres (guarded).
        if (personalized && adaptive?.guards != false) decoder.decide(typed, drawn, previous, suggestSwearWords, before, capital, noter, letterSpaces, shifted())
        val took = (System.nanoTime() - started) / 1_000_000
        for ((context, words) in asked) neural.costsLater(context, words, NeuralAutocorrect.AHEAD) {}
        return if (asked.isEmpty()) null else took
    }

    /** Labs › Keyboard › Neural autocorrect: as [rankCompletions], for the words [predictions] offers after a space
     * in the middle of a sentence: the word pairs' likeliest after the word before and the commonest words,
     * [NEURAL_COMPLETIONS] in all, read with the whole text before them. */
    fun rankPredictions(before: String, post: (() -> Unit) -> Unit, answered: () -> Unit): Rank {
        val neural = decoder.neural?.takeIf { it.active } ?: return Rank.None
        if (standIn || model.language != "en") return Rank.None
        val text = if (before.lastOrNull()?.let { it.isLetter() || it == '\'' || it == '\u2019' } == true) "$before " else before
        if (startsSentence(text) || !text.last().isWhitespace() || text.dropLast(1).lastOrNull()?.let { it in midSentenceMarks } == true) return Rank.None
        if (rankedNext?.first == text) return Rank.Ready
        if (askedNext == text) return Rank.Asked
        val finished = currentToken(text.dropLast(1)) ?: return Rank.None
        val previous = lookup(finished.lowercase())
        val list = nextPool(previous, model.context(previous), NEURAL_COMPLETIONS).take(NEURAL_COMPLETIONS)
        if (list.size < 2) return Rank.None
        askedNext = text
        // Written for the model as the strip shows them ("I", names with their capital).
        neural.costsLater(text, list.map { displayed(it) }, "next words") { costs ->
            post {
                if (askedNext != text) return@post
                rankedNext = text to list.indices.sortedBy { costs[it] }.map { list[it] }
                answered()
            }
        }
        return Rank.Asked
    }

    // A candidate cased as the word was typed, with the capital the strip shows for names and brand spellings.
    private fun shown(word: String) = matchCase(token, displayed(word))
    /** A letter tapped at (x, y); [fast] is how fast it came after the last key (FastTaps.fast), read only while
     * Labs › Keyboard › Looser fast taps is on. */
    fun letter(text: String, x: Double, y: Double, grid: KeyGrid, fast: Double = 0.0) {
        // Labs › Keyboard › Neural autocorrect reads the text before the word while the word is typed.
        if (token.isEmpty() && spatial) decoder.neural?.takeIf { it.active }?.prepare(before)
        token += text; decision = null
        if (spatial && !literalOnly && taps.size < MAX_LENGTH) {
            val loose = fastTaps?.loosening(fast) ?: 1.0
            val tap = decoder.score(grid, x, y, loose)
            val personal = adaptive?.personal(grid)
            taps.add(if (personal != null) decoder.score(personal, x, y, loose) else tap)
            drawn.add(tap)
            if (pointGrid !== grid) { pointGrid = grid; points.clear(); loosening.clear() }
            points.add(KeyPoint(x, y)); loosening.add(loose)
            if (fastTaps != null) speeds.add(fast)
            if (personal != null) personalized = true
            readLive(text, personal ?: grid)
        } else settleLive()
    }
    /** The word read again with its new letter [text], the last of [points]: [token] becomes its likeliest reading. */
    private fun readLive(text: String, grid: KeyGrid) {
        val odds = decoder.liveOdds
        val soFar = (keyed ?: token.dropLast(text.length)) + text
        if (!live || livePaused || standIn || odds == null || odds.model !== model || text.length != 1 ||
            points.size != soFar.length) return settleLive()
        val keys = liveKeys?.takeIf { it.first === grid }?.second ?: LiveWordDecoder.Keyboard(grid, model).also { liveKeys = grid to it }
        fun add(to: LiveWordDecoder, i: Int) = to.add(points[i], model.code(soFar[i].lowercaseChar()))
        // A new word, or one deleted into: read from its first tap.
        val from = reader?.takeIf { it.length == soFar.length - 1 }
        val r = from ?: LiveWordDecoder(odds, keys, previous, decoder.personal?.takeIf { it.size > 0 })
        for (i in (if (from != null) soFar.length - 1 else 0) until soFar.length) if (!add(r, i)) return settleLive()
        reader = r; keyed = soFar
        token = liveSpelling(r.reading(), soFar)
    }
    private fun liveSpelling(letters: IntArray, typed: String): String {
        val spelled = String(CharArray(letters.size) { i ->
            val c = model.character(letters[i]); if (typed[i].isUpperCase()) c.uppercaseChar() else c })
        if (spelled == typed || typed.lowercase() in shorthand && model.language == "en" ||
            blocked(spelled) || liveBlocked(typed, spelled)) return typed
        return spelled
    }
    /** The word goes on as the field shows it: what the keys typed for it is no longer kept. */
    private fun settleLive() {
        if (changed) livePaused = true
        reader = null; keyed = null
    }
    /** [work] with the word as [word], the same letters' taps read as another reading. */
    private inline fun <T> reading(word: String, work: () -> T): T {
        val shown = token
        if (word == shown) return work()
        token = word; decision = null
        try { return work() } finally { token = shown; decision = null }
    }
    /** Labs › Keyboard › Shift changes a word's case: the word as you cased it ([text], the same letters), kept as it is. */
    fun recase(text: String) {
        token = text; taps.clear(); drawn.clear(); decision = null; literalOnly = true; settleLive()
    }
    /** An apostrophe typed inside a contraction ("don't", "o'clock") keeps the word and its earlier letter taps. */
    fun apostrophe(mark: String) {
        token += mark; decision = null; physicalFix = null; settleLive()
    }
    /** Labs › Keyboard › Hardware keyboard: [text] as the physical keyboard made it (a capital, an accent). No tap says
     * which key was meant, so space and the closing marks read the spelling ([HardwareFixes]). */
    fun hardwareLetter(text: String) {
        physical = true; physicalFix = null
        token += text; decision = null
    }
    fun explicit(text: String) {
        token += text; taps.clear(); drawn.clear(); points.clear(); loosening.clear(); speeds.clear(); decision = null; literalOnly = true; physicalFix = null; settleLive()
    }
    fun pop() {
        if (token.isEmpty()) return
        physicalFix = null
        val last = token.last()
        val letterCount = token.count { it != '\'' && it != '\u2019' }
        if (last != '\'' && last != '\u2019' && taps.size == letterCount) {
            taps.removeAt(taps.lastIndex); drawn.removeAt(drawn.lastIndex)
            if (points.isNotEmpty()) { points.removeAt(points.lastIndex); loosening.removeAt(loosening.lastIndex) }
            if (speeds.size > taps.size) speeds.removeAt(speeds.lastIndex)
        }
        settleLive()
        token = token.dropLast(1); decision = null
    }
    private fun decision() = decision ?: guarded(decoder.decide(lookup(token.lowercase()), taps, previous, suggestSwearWords,
        neuralContext(), token.firstOrNull()?.isUpperCase() == true, letterSpaces = letterSpaces, shifted = shifted())).also { decision = it }
    // The word's taps moved by one key, read on the drawn keys whether or not Adaptive touch reads [taps] on your own, made
    // only when the decoder asks; null while Whole word one key off is off or a tap's place on the keys isn't known.
    private fun shifted(): (() -> List<List<SpatialDecoder.Tap>>)? {
        val grid = pointGrid
        if (!shiftedWords || grid == null || points.size != drawn.size || drawn.size != token.length) return null
        var made: List<List<SpatialDecoder.Tap>>? = null
        return { made ?: ShiftedHand.taps(decoder, grid, points, loosening).also { made = it } }
    }
    // Labs › Keyboard › Neural autocorrect reads the word only as space or a mark finishes it ([finish]): the strip's
    // readings while typing stay the word pairs'.
    private var finishing = false
    private fun neuralContext() = if (finishing && decoder.neural?.active == true) before else null
    // Adaptive touch's centres rank the readings, but space corrects a word only when the drawn centres would correct it
    // too, and puts in their reading unless yours also clears their margin: never a correction the keyboard wouldn't make
    // without them. Stricter than iPhone's AutocorrectEngine.decoderBaselineKeys, whose margin check alone let a reading
    // the drawn centres never consider change a word they leave ("sun" to "su", "Mary" to "Matt" in the gate).
    private fun guarded(personal: SpatialDecoder.Decision): SpatialDecoder.Decision {
        val replace = personal.replace
        if (!personalized || replace == null || adaptive?.guards == false) return personal
        val typed = lookup(token.lowercase())
        val own = decoder.decide(typed, drawn, previous, suggestSwearWords, neuralContext(),
            token.firstOrNull()?.isUpperCase() == true, letterSpaces = letterSpaces, shifted = shifted()).replace
        val kept = when {
            own == null -> null
            own.equals(replace, ignoreCase = true) -> replace
            decoder.replaces(replace, typed, drawn, previous, suggestSwearWords) == true -> replace
            else -> own
        }
        return if (kept == replace) personal else SpatialDecoder.Decision(kept, personal.readings)
    }
    // Your own words are always yours to offer, as iOS offers UILexicon terms.
    private fun blocked(spelling: String) = model.neverSuggest.blocks(lookup(spelling.lowercase()), suggestSwearWords, previous) &&
        decoder.personal?.owns(spelling) != true
    /** The key a touch near a key's edge presses (iOS FullKeyboardEngine.key(at:), #2091): the key it
     * landed on ([hit]), or a neighbouring letter whose touch area is within [REACH] of it and which
     * is enough likelier to come next in the word, by the word list ("th" then a touch on the e/d
     * border types e). [near] gives each neighbouring letter's distance from the touch to its touch
     * area, in dp (iOS's points), only those under [REACH]; [keys] is every letter on the keyboard,
     * so a letter without a key of its own counts as its base letter's (é as e). Only while
     * autocorrect is on in a word field, never with caps lock; the keyboard decides that. */
    fun likelierKey(before: String, hit: Char, near: Map<Char, Double>, keys: Collection<Char>): Char {
        if (standIn || near.isEmpty()) return hit
        val token = currentToken(before)
        if (token == null && before.lastOrNull()?.let { it.isLetterOrDigit() || it == '\'' || it == '\u2019' } == true) return hit
        return likelierKey(token, if (token == null) before else before.dropLast(token.length), hit, near, keys)
    }
    /** [likelierKey]'s letter from the word this keyboard is already typing ([token]) and the text before it ([before],
     * as [reset] was given it), so the app's field is never read for it: getTextBeforeCursor waits on the app's main
     * thread, up to 2 s on a busy app. The keyboard resets the word whenever the caret moves where it did not expect it
     * ([KeyboardEngine.updateSelection]), so it is the field's word whenever this is asked. */
    fun likelierKey(hit: Char, near: Map<Char, Double>, keys: Collection<Char>): Char {
        if (standIn || near.isEmpty()) return hit
        val typed = token.takeIf { it.isNotEmpty() }
        if (typed == null && before.lastOrNull()?.let { it.isLetterOrDigit() || it == '\'' || it == '\u2019' } == true) return hit
        return likelierKey(typed, before, hit, near, keys)
    }
    // [token] is the word right before the cursor, or null; [rest] is the text before it.
    private fun likelierKey(token: String?, rest: String, hit: Char, near: Map<Char, Double>,
                            keys: Collection<Char>): Char {
        val continuations = model.continuations(lookup((token ?: "").lowercase())) ?: return hit
        val keyed = keys.mapTo(HashSet()) { model.code(it.lowercaseChar()) }
        val mass = DoubleArray(continuations.size)
        for (code in 1 until continuations.size) if (continuations[code] > 0)
            mass[if (code in keyed) code else model.bases[code]] += continuations[code]
        val total = mass.sum()
        // Right after an elided article or pronoun ("l", "qu"), the apostrophe key is the likeliest: the
        // books split the commonest elisions off ("l'", "d'"), so the word list can't say so itself.
        val elided = token != null && lookup(token.lowercase()) in ELISIONS[model.language].orEmpty() &&
            rest.lastOrNull().let { boundary(it) }
        if (elided && model.apostrophe != 0) mass[model.apostrophe] = maxOf(mass[model.apostrophe], total)
        fun odds(c: Char) = model.code(c.lowercaseChar()).takeIf { it != 0 }?.let { kotlin.math.ln(mass[it] + total * 1e-4) }
        var best = hit
        var bestScore = odds(hit) ?: return hit
        for ((c, distance) in near) {
            if (distance >= REACH) continue
            val score = (odds(c) ?: continue) - ODDS_PER_DP * distance
            if (score > bestScore) { best = c; bestScore = score }
        }
        return if (hit.isUpperCase()) best.uppercaseChar() else best
    }

    /** Whether a letter typed after `before` starts a word the keyboard should read: after a space or
     * an opening mark (`boundary`), and in French and Italian also right after an elided article
     * or pronoun ("l'", "qu'", "dell'"), so "l'hpmme" is read as "homme" after "l'". After a slash only between
     * words ([slashedWords]). */
    fun startsWord(before: String): Boolean {
        val last = before.lastOrNull()
        if (last == '\'' || last == '\u2019') {
            val prev = before.getOrNull(before.length - 2)
            if (prev == null || !prev.isLetterOrDigit()) return true
            val elisions = ELISIONS[model.language] ?: return false
            val prefix = before.dropLast(1).takeLastWhile { it.isLetter() }.lowercase(Locale.ROOT)
            return prefix in elisions && before.dropLast(1 + prefix.length).lastOrNull().let { boundary(it) }
        }
        return boundary(last) || (last == '/' && slashedWords(before))
    }

    /** Whether the slash ending `before` stands between words ("flow/", "red/green/"): everything since the last
     * boundary is words of two letters or more that a dictionary knows, one slash after each. A link, a path, a
     * repository ("https://", "/usr/", "yendo-eng/"), a command ("/btw") and "w/o" are not. */
    private fun slashedWords(before: String): Boolean {
        val run = before.takeLastWhile { !boundary(it) }
        return run.dropLast(1).split('/').all { it.length >= 2 && it.all(Char::isLetter) && knows(it.lowercase(Locale.ROOT)) }
    }

    /** Your text replacement whose shortcut ends `before` (the text before the cursor), from the personal
     * dictionary: on space, a closing mark or return, put it in before anything else, autocorrect on
     * or off (iOS #2152, #2173). Null when no shortcut ends the text. */
    fun textReplacement(before: String): Correction? = decoder.personal?.replacement(before)
    // A capitalised word of yours that is also an ordinary lowercase word ("Will", "Bill") stays
    // lowercase when typed so, as iOS's withoutStrayCapital.
    private fun ordinary(word: String) = word.lowercase().let { model.index(it) >= 0 && (model.capitals?.percent(it) ?: -1) < 95 }
    private fun yours(word: String): String =
        if (token.firstOrNull()?.isUpperCase() != true && word.drop(1).none { it.isUpperCase() } && ordinary(word)) word.lowercase()
        else matchCase(token, word)
    fun literalChip(suggestions: List<String>) = token.takeIf { it.isNotEmpty() && (suggestions.isEmpty() || blocked(it)) }
    private fun protected() = token.drop(1).any { it.isUpperCase() } ||
        (model.language == "en" && token.lowercase() in shorthand)
    private fun cased(s: String) =
        if (token.firstOrNull()?.isUpperCase() == true && s.drop(1).none { it.isUpperCase() })
            s.replaceFirstChar { it.uppercase(Locale.ROOT) }
        else s
    /** What space puts in place of the word alone, or null. */
    fun replacement(): String? {
        val r = reader
        if (!changed || r == null) return plainReplacement()
        // Space decides as it always has, from the letters the keys typed: its own fix of them, and a word they spell kept.
        // It reads what the live reading can't (a letter missed or doubled, two words run together, the whole sentence
        // with Neural autocorrect). Only where it has nothing does the reading stand, read once more as a finished word,
        // with its apostrophe, accent or capital. (iPhone Hex keeps the reading always, with the neural model's odds in
        // it; without them that made 0.1 to 0.5 points more words wrong after space than this.)
        val typed = typed
        val final = reading(typed) { plainReplacement() } ?: if (knows(typed)) typed else {
            val whole = liveSpelling(r.finished(known = false), typed)
            if (whole == typed) whole else reading(whole) { plainReplacement() ?: whole }
        }
        return final.takeIf { it != token }
    }
    private fun plainReplacement(): String? {
        val fix = withCapitals() ?: return null
        if (addsCapitals || token.any { it.isUpperCase() } || decoder.personal?.owns(fix) == true) return fix
        return fix.lowercase(Locale.ROOT).takeIf { it != token }
    }
    private fun withCapitals(): String? {
        // A stand-in changes nothing on space or a mark: English's fixes and your own spellings alike wait
        // for a layout or a language with a model. Your shortcuts go in through textReplacement before it.
        if (standIn || token.isEmpty()) return null
        val personal = decoder.personal
        personal?.shortcut(lookup(token))?.let { return it }
        // Your own word: never corrected into another, and spelled your way ("github" -> "GitHub").
        personal?.index(lookup(token))?.takeIf { it >= 0 }?.let { return yours(personal.text(it)).takeIf { s -> s != token } }
        if (literalOnly || blocked(token)) return null
        val lower = lookup(token.lowercase(Locale.ROOT))
        val allCaps = token.length >= 2 && token.all { it.isUpperCase() }
        if (token.drop(1).any { it.isUpperCase() } && !allCaps) return null
        if (model.language == "en" && lower in shorthand) return null
        // A Portuguese verb after a word that says a verb follows stays the verb ("ela pratica", not "prática").
        if (ContextWords.keepsVerb(model.language, lower, previousText)) return null
        // A word the same letters spell with an apostrophe or an accent, or one that sounds alike,
        // chosen by the word before when it says so clearly ("yes id" -> "yes I'd", "the id" stays).
        if (!allCaps && '\'' !in token && '\u2019' !in token) ContextWords.choice(model, token, previousText, null, sentenceStart)
            ?.takeUnless(::blocked)?.let { return it }
        if (model.language == "en") {
            englishFixes[lower]?.takeUnless(::blocked)?.let { return if (allCaps) {
                if (token.length >= 3) it.uppercase(Locale.ROOT) else null
            } else cased(it) }
        }
        if (allCaps) return null
        // A word typed on a physical keyboard has no taps to read: its spelling, the word before and the lists decide,
        // never the keys (Labs › Keyboard › Hardware keyboard).
        if (physical && taps.isEmpty()) return spellingFix() ?: capitalised(token)
        if (!spatial) return capitalised(token)
        // A name, day or place typed in lowercase takes its capital ("mary" -> "Mary", "paros" -> "Paris"),
        // a German noun takes its capital ("haus" -> "Haus"), English "i'm"/"i'll" take "I", and a word with
        // a spelling of its own takes it ("github" -> "GitHub", "Chatgpt" -> "ChatGPT").
        val fix = decision().replace?.let { if (decoder.personal?.owns(it) == true) yours(it) else cased(it) } ?: return capitalised(token)
        if (' ' in fix) {
            val words = fix.split(' ')
            return words.mapIndexed { i, w ->
                val prev = if (i == 0) previousText else words[i - 1].lowercase(Locale.ROOT)
                val allowDet = letterSpaces && model.language == "de"
                modelCased(w, prev, allowDeterminer = allowDet) ?: w
            }.joinToString(" ")
        }
        return capitalised(fix) ?: fix
    }

    /** Labs › Keyboard › Hardware keyboard: the word as space should spell it ([HardwareFixes]), cased as the strip shows
     * it — a name or a brand with its own spelling, a capital typed kept — or null to leave it exactly as typed. */
    private fun spellingFix(): String? {
        physicalFix?.let { if (it.first == token) return it.second }
        val now = HardwareFixes.fix(model, decoder.personal, lookup(token.lowercase(Locale.ROOT)), previousText,
            suggestSwearWords) { blocked(it) }?.let { capitalised(it) ?: cased(it) }
        physicalFix = token to now
        return now
    }

    /** A swiped reading ([SwipeReader]'s: the model's lowercase spelling, a contraction such as "I'm", or your own
     * word) as it goes in mid-sentence after [previous] (lowercase, or null), iPhone Hex's swipeCased: "i" and its
     * contractions, names the books nearly always capitalise and German nouns take their capital (as the tap decoder
     * gives them), your own words keep your spelling unless that is an ordinary word with a stray capital ("Will").
     * With Auto-capitalisation off, no capital you didn't type, your own spellings aside. */
    fun swiped(reading: String, previous: String?): String {
        val own = decoder.personal?.owns(reading) == true
        if (!addsCapitals) return if (own) reading else reading.lowercase(Locale.ROOT)
        if (own) return if (reading.drop(1).none { it.isUpperCase() } && ordinary(reading)) reading.lowercase(Locale.ROOT) else reading
        val lower = reading.lowercase(Locale.ROOT)
        return modelCased(lower, previous, allowDeterminer = true) ?: lower
    }

    // Canonical mid-sentence model casing across display, tap autocorrect, multi-word splits and swipes.
    private fun modelCased(word: String, before: String? = previousText, allowDeterminer: Boolean = true): String? {
        val lower = lookup(word.lowercase(Locale.ROOT))
        if (model.language == "en" && (lower == "i" || lower.startsWith("i'")))
            return ("I" + word.drop(1)).takeIf { it != word }
        if (lower.length < 2) return null
        model.spellings?.of(lower)?.let { return it.takeIf { s -> s != word } }
        if (word != word.lowercase(Locale.ROOT)) return null
        val share = model.capitals?.percent(lower) ?: return null
        if (share < 95 && !(allowDeterminer && model.language == "de" && share >= 50 && before in germanDeterminers)) return null
        val first = word.first().uppercase(Locale.ROOT)
        return if (first.length == 1) (first + word.drop(1)).takeIf { it != word } else null
    }

    private fun capitalised(word: String, before: String? = previousText): String? =
        modelCased(word, before, allowDeterminer = true)

    /** What a space (or a closing mark, [ending]) does as it finishes the word: the word's own fix,
     * the word before revised now that this one follows ("well see" -> "we'll see"), or both words
     * joined when the space between them was tapped for a letter ("deli ate" -> "delicate"). Null
     * leaves the text as typed. [space] is where the space bar was tapped, in [grid]'s coordinates.
     * [commit] spells a replacement as it will actually go in (Labs › Keyboard › Smart quotes turns
     * its apostrophes into ’), so the word kept for the next word's revision is the one inserted.
     * Call it once per space or mark, then `reset` with the text after it. */
    @JvmOverloads
    fun finish(ending: Char = ' ', space: KeyPoint? = null, grid: KeyGrid? = null,
               commit: (String) -> String = { it },
               blocked: (String, String) -> Boolean = { _, _ -> false }): Correction? {
        val word = finished
        finished = null; pending = null
        if (standIn || token.isEmpty() || (ending == '.' && token.lowercase(Locale.ROOT) in abbreviations)) return null
        var result: Correction? = null
        // Joins read the taps on the drawn keys alone: Adaptive touch never joins two words its own way.
        if (word?.taps != null && word.space != null && spatial && !literalOnly && drawn.size == token.length &&
            listOf(word.typed, token).none { it.lowercase(Locale.ROOT) in shorthand || decoder.personal?.owns(it) == true }) {
            val prev = previousWord(before.dropLast(word.text.length + 1)).takeIf { it.isNotEmpty() }
            decoder.merge(word.typed.lowercase(Locale.ROOT), word.taps, word.space, word.reach, token.lowercase(Locale.ROOT), drawn,
                model.context(prev.orEmpty()), knows(word.typed), knows(token), suggestSwearWords)?.let { merged ->
                val joined = Correction(word.text + " " + token, matchCase(word.typed, merged))
                if (!blocked(joined.original, commit(joined.replacement))) result = joined
            }
        }
        if (result == null) {
            // The neural model reads the finished word with the text before it, so the decision is made again.
            val fix = if (decoder.neural?.active != true) replacement() else {
                finishing = true; decision = null
                try { replacement() } finally { finishing = false; decision = null }
            }?.takeUnless { blocked(typed, commit(it)) }
            val now = fix ?: token
            // A word typed or corrected with an apostrophe is left as it is, whether that apostrophe
            // is straight or the smart ’ (Labs › Keyboard › Smart quotes), and so is a Portuguese word
            // typed with an accent held for it.
            val revised = if (word != null && '\'' !in lookup(word.typed) &&
                !ContextWords.keepsTypedAccent(model.language, word.typed))
                revision(word.text, now)?.takeUnless { blocked(word.text + " " + token, commit("$it $now")) }
            else null
            if (fix != null || revised != null)
                result = Correction((if (revised != null) word!!.text + " " else "") + token, (revised?.let { "$it " } ?: "") + now)
        }
        result = result?.let { Correction(it.original, commit(it.replacement)) }
            ?.takeUnless { blocked(it.original, it.replacement) }
        if (ending == ' ') remember(result, space, grid)
        // Shown already as it stays: a correction all the same, which can be taken back.
        if (changed) return (result ?: Correction(token, token)).let { it.copy(typed = it.original.dropLast(token.length) + typed) }
        return result
    }

    // The word before, revised now that `next` follows it, or null: words the context decides
    // (`ContextWords`); a word typed with its own apostrophe never gets here.
    private fun revision(text: String, next: String): String? {
        if (!ContextWords.decides(model.language) || text.isEmpty() || (model.language == "en" && text.length < 2)) return null
        // ContextWords knows the straight spellings, so a word inserted with a smart apostrophe
        // ("it’s") is looked up by the straight one ("it's").
        val key = lookup(text)
        // Typed in capitals, left alone; one capital letter is a sentence's start ("E andato" -> "È andato").
        if (text.length >= 2 && text == text.uppercase() && text != text.lowercase() && !key.startsWith("I'")) return null
        val rest = before.dropLast(text.length + 1)
        val prev = previousWord(rest).takeIf { it.isNotEmpty() }
        val choice = ContextWords.choice(model, key, prev, next.substringBefore(' ').lowercase(), startsSentence(rest)) ?: return null
        if (model.neverSuggest.blocks(choice.lowercase(), suggestSwearWords, model.context(prev.orEmpty()))) return null
        return if (addsCapitals || text.first().isUpperCase()) choice else choice.lowercase().takeIf { it != key }
    }

    /** Whether a dictionary has this spelling: the model's words, its spellings list, its shorthand or your own words. */
    fun knows(spelling: String) = lookup(spelling.lowercase()).let {
        model.index(it) >= 0 || model.known(it) || it in shorthand || (decoder.personal?.index(it) ?: -1) >= 0
    }

    // Keeps the word this space finished for the next word's revision or join. After a split or a
    // join it reads other letters than were typed: kept as it reads, without taps.
    private fun remember(result: Correction?, space: KeyPoint?, grid: KeyGrid?) {
        val full = before + token
        val after = (if (result == null) full else full.dropLast(result.original.length) + result.replacement) + " "
        val text = after.dropLast(1).takeLastWhile { it.isLetter() || it == '\'' || it == '\u2019' }
        if (text.isEmpty()) return
        val sameLetters = text.count { it != '\'' && it != '\u2019' } == token.length
        val wordTaps = if (sameLetters && spatial && !literalOnly && drawn.size == token.length) ArrayList(drawn) else null
        val spaceTap = if (wordTaps != null && space != null && grid != null) decoder.score(grid, space.x, space.y) else null
        val reach = if (spaceTap != null) decoder.rowCost(grid!!, space!!.x, space.y) else Double.POSITIVE_INFINITY
        pending = Finished(text, if (sameLetters) token else text, wordTaps, spaceTap, reach, after)
    }
    fun suggestions(): List<String> {
        if (standIn || token.length !in 1..MAX_LENGTH) return emptyList()
        val options = LinkedHashMap<String, Int>()
        for (w in model.completions(lookup(token.lowercase()), suggestSwearWords, previous)) options[model.text(w)] = model.frequencyCost(w)
        if (spatial && options.size < 3 && token.length >= 2 && !protected()) for (r in decision().readings)
            options.putIfAbsent(r.text, r.frequency)
        return options.entries.sortedWith(compareBy<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(3).map { cased(it.key) }
    }
    companion object {
        const val MAX_LENGTH = 32
        /** How many completions Labs › Keyboard › Neural autocorrect reads, in two of the model's batches: the 11
         * commonest "go…" words leave out "gonna". */
        const val NEURAL_COMPLETIONS = 24
        /** Words a revisited word offers beside what autocorrect replaced (Keyboard › Fix earlier words). */
        const val REVISIT_WORDS = 3
        /** Next words [predictions] offers after a space: three for the strip's slots, and with Labs › Keyboard › More
         * suggestions the rest a scroll away, as completions are. */
        const val NEXT_WORDS = 8
        /** Words the strip offers for an earlier word with Labs › Keyboard › More suggestions: three in its slots, the
         * rest a scroll away. */
        const val REVISIT_SHOWN = 8
        /** How much less likely than the word as it stands, in nats, an offer for a revisited word may be. */
        const val REVISIT_MARGIN = 10.0
        /** Labs › Keyboard › Neural autocorrect reads this many of a revisited word's readings, within this margin. */
        const val NEURAL_REVISIT = 8
        const val NEURAL_REVISIT_MARGIN = 20.0
        /** How much of the sentence after a revisited word the model reads with each reading. */
        const val REVISIT_REST_CHARS = 80

        /** What Neural autocorrect scores for each of [pool]: the reading with [after] (the text after the word) up to
         * its sentence's end, so the words after it count as well as those before. */
        fun revisitWords(pool: List<Revisited>, after: String): List<String> {
            var rest = after.take(REVISIT_REST_CHARS)
            val end = rest.indexOfFirst { it == '\n' || it == '.' || it == '!' || it == '?' }
            rest = if (end >= 0) rest.substring(0, end + 1)
                else if (after.length > REVISIT_REST_CHARS && ' ' in rest) rest.substring(0, rest.lastIndexOf(' ')) else rest
            return pool.map { it.text + rest.trimEnd() }
        }

        /** The words to offer from [pool] in Neural autocorrect's order: each reading's taps and [weight] times the
         * model's [costs] for it in its sentence ([revisitWords]), none much less likely than the word as it stands
         * ([REVISIT_MARGIN], as the word pairs'); null when the answer doesn't fit. */
        fun revisitOrder(pool: List<Revisited>, costs: DoubleArray, weight: Double, margin: Double = REVISIT_MARGIN): List<String>? {
            if (costs.size != pool.size || costs.any { !it.isFinite() }) return null
            val total = DoubleArray(pool.size) { pool[it].spatial + weight * costs[it] }
            val own = pool.indices.firstOrNull { pool[it].stands }?.let { total[it] } ?: Double.POSITIVE_INFINITY
            return pool.indices.filter { !pool[it].stands && total[it] <= own + margin }.sortedBy { total[it] }.map { pool[it].text }
        }
        /** How far past its own touch area a likelier letter may reach, in dp, and the nats of odds
         * (ln of how many times likelier) it needs for each dp it claims (iOS letterReach, letterOddsPerPoint). */
        const val REACH = 5.0
        const val ODDS_PER_DP = .8
        // Words the strip offers in place of these, but space never puts in: each is a word too.
        val suggestOnly = mapOf("ill" to "I'll", "id" to "I'd", "were" to "we're", "wed" to "we'd",
            "well" to "we'll", "its" to "it's", "lets" to "let's", "hell" to "he'll", "shell" to "she'll")
        // Hex's own short lists, as iOS: a sentence's common first words, a clause's after a comma, and
        // the commonest words for next-word slots the model can't fill.
        private val sentenceStarters = mapOf("en" to listOf("I", "the", "I'm"), "es" to listOf("yo", "el", "la"),
            "de" to listOf("ich", "das", "die"), "nb" to listOf("jeg", "det", "vi"), "fr" to listOf("je", "le", "la"),
            "it" to listOf("io", "il", "la"), "pt" to listOf("eu", "o", "a"))
        private val clauseStarters = mapOf("en" to listOf("I", "but", "and"), "es" to listOf("que", "pero", "y"),
            "de" to listOf("und", "aber", "ich"), "nb" to listOf("og", "men", "jeg"), "fr" to listOf("et", "mais", "je"),
            "it" to listOf("e", "ma", "che"), "pt" to listOf("e", "mas", "que"))
        private val commonWords = mapOf("en" to listOf("the", "to", "and", "a", "I", "of"),
            "es" to listOf("de", "que", "y", "la", "el", "en"), "de" to listOf("und", "die", "der", "ich", "ist", "das"),
            "nb" to listOf("og", "i", "det", "er", "på", "som"), "fr" to listOf("de", "la", "et", "le", "je", "à"),
            "it" to listOf("di", "e", "che", "la", "il", "a"), "pt" to listOf("de", "a", "o", "que", "e", "em"))
        private val midSentenceMarks = ",;:)\"'\u201D\u2019\u2014"
        /** The word right before the cursor, or null inside a handle, path, address or number. */
        fun currentToken(before: CharSequence): String? {
            var start = before.length
            while (start > 0) {
                val c = before[start - 1]
                if (c.isLetter() || ((c == '\'' || c == '\u2019') && start < before.length && start >= 2 &&
                        before[start - 2].isLetter())) start-- else break
            }
            if (start == before.length) return null
            if (start > 0 && before[start - 1].let { it in "@/.#_-:" || it.isDigit() }) return null
            return before.substring(start).takeIf { it.first().isLetter() }
        }
        /** Marks that close a word and correct it as space does. */
        fun endsWord(c: Char) = c in ",.!?;:)\"\u201D"
        // A period after these makes an abbreviation ("approx.", "etc."), never a typo.
        private val abbreviations = ("approx appt apt assn asst ave blvd cf co corp dept dr eg est etc fig govt ie inc jr lb " +
            "lbs ltd misc mr mrs ms mt no nr oz pp prof pt rd sr st vol vs wk yr").split(' ').toSet()
        // Whether the next word starts a sentence: the start, a new line, or . ! ? (and closing quotes
        // or brackets) and a space.
        fun startsSentence(before: String): Boolean {
            val last = before.lastOrNull() ?: return true
            if (last == '\n') return true
            if (!last.isWhitespace()) return false
            var rest = before.trimEnd { it.isWhitespace() && it != '\n' }
            val written = rest.lastOrNull() ?: return true
            if (written == '\n') return true
            rest = rest.trimEnd { it in "\"')]\u201D\u2019" }
            return rest.lastOrNull()?.let { it in ".!?" } ?: false
        }
        // After these German writes the noun with a capital ("das Haus", "im Haus", "mein Haus"), so
        // a word the books write both ways is a noun here (iOS GermanCapitals.determiners).
        private val germanDeterminers = ("der die das den dem des ein eine einen einem einer eines kein keine keinen keinem " +
            "keiner keines mein meine meinen meinem meiner meines dein deine deinen deinem deiner deines sein seine " +
            "seinen seinem seiner seines ihre ihren ihrem ihrer ihres unser unsere unseren unserem unserer unseres euer " +
            "eure euren eurem eurer eures dies dieser diese dieses diesem diesen jeder jede jedes jedem jeden im in am " +
            "zum zur vom beim ins ans").split(' ').toSet()
        // Hosts give a window of the text: compare its last 64 characters once both are that long.
        private fun sameText(a: String, b: String) =
            if (a.length >= 64 && b.length >= 64) a.takeLast(64) == b.takeLast(64) else a == b
        // `target` cased as `typed` was: all capitals, or a capital first letter unless `target` has internal capitals ("iPhone").
        private fun matchCase(typed: String, target: String) = when {
            typed.length >= 2 && typed.all { it.isUpperCase() } -> target.uppercase(Locale.ROOT)
            typed.firstOrNull()?.isUpperCase() == true && target.drop(1).none { it.isUpperCase() } ->
                target.replaceFirstChar { it.uppercase(Locale.ROOT) }
            else -> target
        }
        private val shorthand = "ok okay ty thx pls plz tmrw tbh idk imo imho lol lmao omg brb btw afaik fyi nvm rn irl jk np yw smh ikr ngl fr gg dm pr prs ci ui ux ios macos api apis url urls json sql ssh cli gpu cpu ram sdk hex wisp seer rune kit gonna wanna gotta kinda sorta yeah yep nope nah hey yo".split(' ').toSet()
        /** [text] with a smart apostrophe as the straight one the model and the personal dictionary store, so
         * a word typed with ’ completes and corrects as the same word typed with '. */
        private fun lookup(text: String) = text.replace('\u2019', '\'')
        // The word before the cursor, lowercase; an elided one without its apostrophe ("l'" as "l").
        fun previousWord(before: String) = before.trimEnd().takeLastWhile { it.isLetter() || it == '\'' || it == '\u2019' }
            .lowercase(Locale.ROOT).replace('\u2019', '\'').trimEnd('\'')
        // The remainder of an elision must be one of the model's reasonably common words: its unigram
        // cost in eighths of a nat at most this. "uva" (93) and "insalata" (98) fit; the junk report's
        // "om" (99), "ae" (100), "ol" (104) and the rest (114 to 120) do not.
        private const val ELISION_REST_COST = 98
        // A run-together spelling the books list ("laltro", "lanno") is read as an elision only when the
        // word after it is much likelier: at least this many nats, about 1,450 times, since a books cost
        // already includes a 0.92-nat backoff. It sits between the lowest wanted case ("lanno", 8.55
        // nats) and the highest unwanted one ("noh", 8.05).
        private const val ELISION_MARGIN = 8.2
        // The only Italian words whose h an elision takes.
        private val ITALIAN_AVERE = setOf("ho", "hai", "ha", "hanno")
        // The articles and pronouns French and Italian elide before a vowel; a word starts after them.
        private val ELISIONS = mapOf(
            "fr" to setOf("c", "d", "j", "l", "m", "n", "s", "t", "qu", "jusqu", "lorsqu", "puisqu", "quoiqu", "presqu"),
            "it" to setOf("c", "d", "l", "m", "n", "s", "t", "v", "un", "all", "dall", "dell", "nell", "sull", "coll",
                "quest", "quell", "bell", "sant", "tutt", "nessun", "buon"))
        // Elisions that are also a masculine truncation, which takes no apostrophe ("un amico").
        private val TRUNCATIONS = mapOf("it" to setOf("un", "nessun", "buon"))
        // How much cheaper, in nats, the two words apart must be than an elided spelling to drop it
        // ("un'altro" by 5.25); words of either gender stay under it (the most, "un'ex", by 2.5).
        private const val TRUNCATION_MARGIN = 3.0
        fun boundary(c: Char?) = c == null || c.isWhitespace() || c in "([{“‘'«‹„¿¡\",;!?—–"
        /** Whether [before] ends in a word with no space after it yet ("up to", "you'll"): next words
         * follow it as if the space were typed, and a next word picked there puts that space in first. */
        fun endsBareWord(before: String) = before.lastOrNull()?.let { it.isLetter() || it == '\'' || it == '\u2019' } == true
    }
}
