package ly.anoma.hex.typing

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import ly.anoma.hex.keyboard.CustomHeight
import ly.anoma.hex.keyboard.HardwareShortcut
import ly.anoma.hex.keyboard.HeldDeleteWords
import ly.anoma.hex.keyboard.HoldDelay
import ly.anoma.hex.keyboard.KeyClick
import ly.anoma.hex.keyboard.KeyVibration
import ly.anoma.hex.keyboard.KeyboardHeight
import ly.anoma.hex.keyboard.KeyColor
import ly.anoma.hex.keyboard.HoldSpace
import ly.anoma.hex.speech.Spoken

internal class TypingPreferences(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("typing", Context.MODE_PRIVATE))
    var layout: Spoken?
        get() = Spoken.matching(prefs.getString("layout", null))
        set(value) { prefs.edit().putString("layout", value?.layoutCode).apply() }
    /** Settings › Keyboard › Auto-capitalisation: shift comes on where the field asks for a capital. On by default. */
    var autoCapitalize: Boolean
        get() = prefs.getBoolean("autoCapitalize", true)
        set(value) { prefs.edit().putBoolean("autoCapitalize", value).apply() }
    var autocorrect: Boolean
        get() = prefs.getBoolean("autocorrect", true)
        set(value) { prefs.edit().putBoolean("autocorrect", value).apply() }
    var suggestSwearWords: Boolean
        get() = prefs.getBoolean(SUGGEST_SWEAR_WORDS, false)
        set(value) { prefs.edit().putBoolean(SUGGEST_SWEAR_WORDS, value).apply() }
    var spatial: Boolean
        get() = prefs.getBoolean("spatial", true)
        set(value) { prefs.edit().putBoolean("spatial", value).apply() }
    /** Keyboard › Swipe typing: slide through a word's letters to type it. On by default, as on iPhone and Gboard. */
    var swipe: Boolean
        get() = prefs.getBoolean("swipe", true)
        set(value) { prefs.edit().putBoolean("swipe", value).apply() }
    var popups: Boolean
        get() = prefs.getBoolean("popups", true)
        set(value) { prefs.edit().putBoolean("popups", value).apply() }
    var haptics: Boolean
        get() = prefs.getBoolean("haptics", true)
        set(value) { prefs.edit().putBoolean("haptics", value).apply() }
    /** Keyboard › Stronger autocorrect: corrects words further from the one meant (SpatialDecoder.strong). Off by default. */
    var strongAutocorrect: Boolean
        get() = prefs.getBoolean("strongAutocorrect", false)
        set(value) { prefs.edit().putBoolean("strongAutocorrect", value).apply() }
    /** Labs › Keyboard › Symbols on letter keys: a held second or third row key offers its symbol first. */
    var letterSymbols: Boolean
        get() = prefs.getBoolean("letterSymbols", false)
        set(value) { prefs.edit().putBoolean("letterSymbols", value).apply() }
    /** Labs › Keyboard › Shift changes a word's case ([ly.anoma.hex.keyboard.WordCase]). */
    var shiftRecases: Boolean
        get() = prefs.getBoolean(SHIFT_RECASES, false)
        set(value) { prefs.edit().putBoolean(SHIFT_RECASES, value).apply() }
    /** Labs › Keyboard › Number row: the digits above the letters. Off by default. */
    var numberRow: Boolean
        get() = prefs.getBoolean(NUMBER_ROW, false)
        set(value) { prefs.edit().putBoolean(NUMBER_ROW, value).apply() }
    /** Keyboard › Remove bottom margin: no gap under the bottom row, so the keys sit on the system's
     * bar. Off by default (Gboard's 12.2 dp gap). */
    var snugBottom: Boolean
        get() = prefs.getBoolean(SNUG_BOTTOM, false)
        set(value) { prefs.edit().putBoolean(SNUG_BOTTOM, value).apply() }
    /** Keyboard › Fix earlier words: going back into a word offers other words for it. Off by default. */
    var fixEarlierWords: Boolean
        get() = prefs.getBoolean("fixEarlierWords", false)
        set(value) { prefs.edit().putBoolean("fixEarlierWords", value).apply() }
    /** Labs › Keyboard › Local currency: the phone's own currency on the ?123 page and d's held symbol
     * instead of $. Off by default. */
    var localCurrency: Boolean
        get() = prefs.getBoolean(LOCAL_CURRENCY, false)
        set(value) { prefs.edit().putBoolean(LOCAL_CURRENCY, value).apply() }
    /** Labs › Keyboard › Emoji suggestions: the word being typed's emoji in the strip, off by default. */
    var emojiSuggestions: Boolean
        get() = prefs.getBoolean(EMOJI_SUGGESTIONS, false)
        set(value) { prefs.edit().putBoolean(EMOJI_SUGGESTIONS, value).apply() }
    /** Labs › Keyboard › Emoji search: a search bar atop the emoji panel, the keys typing into it. Off by default. */
    var emojiSearch: Boolean
        get() = prefs.getBoolean(EMOJI_SEARCH, false)
        set(value) { prefs.edit().putBoolean(EMOJI_SEARCH, value).apply() }
    /** Labs › Keyboard › Emoji shortcodes: a ":name" typed offers its emoji in the strip, and a closing ":" puts in the
     * one the name names. Off by default. */
    var emojiShortcodes: Boolean
        get() = prefs.getBoolean(EMOJI_SHORTCODES, false)
        set(value) { prefs.edit().putBoolean(EMOJI_SHORTCODES, value).apply() }
    /** Labs › Keyboard › Typing log: keys, picks and the text around the cursor kept on this phone to diagnose
     * spacing and punctuation. Off by default. */
    var typingLog: Boolean
        get() = prefs.getBoolean(TYPING_LOG, false)
        set(value) { prefs.edit().putBoolean(TYPING_LOG, value).apply() }
    /** Labs › Keyboard › Emoji favourites: a row above the picker's grid with the emoji you pin, then the ones you use
     * most. Off by default. */
    var emojiFavourites: Boolean
        get() = prefs.getBoolean(EMOJI_FAVOURITES, false)
        set(value) { prefs.edit().putBoolean(EMOJI_FAVOURITES, value).apply() }
    /** Labs › Keyboard › Emoji favourites' pins, in the order they were pinned ([EmojiFavourites]); kept while the lab
     * is off, and only emoji, never what you wrote. */
    var pinnedEmoji: List<String>
        get() = prefs.getString(PINNED_EMOJI, null)?.split(",")?.filter { it.isNotEmpty() }.orEmpty()
        set(value) { prefs.edit().putString(PINNED_EMOJI, value.joinToString(",")).apply() }
    /** Labs › Keyboard › Keyboard tools: emoji, paste, settings and undo in the strip, off by default. */
    var keyboardTools: Boolean
        get() = prefs.getBoolean(KEYBOARD_TOOLS, false)
        set(value) { prefs.edit().putBoolean(KEYBOARD_TOOLS, value).apply() }
    /** Labs › Keyboard › Keyboard tools between words: with Keyboard tools on, the tools take the strip's line after a
     * sentence ends, and a key at the strip's start swaps next words for them ([ly.anoma.hex.keyboard.KeyboardTools],
     * #3235). Off by default. */
    var toolsBetweenWords: Boolean
        get() = prefs.getBoolean(TOOLS_BETWEEN_WORDS, false)
        set(value) { prefs.edit().putBoolean(TOOLS_BETWEEN_WORDS, value).apply() }
    /** Labs › Keyboard › Smart quotes: typographic ’ ‘ “ ” for the quote keys, suggestions and
     * dictation, off by default. */
    var smartQuotes: Boolean
        get() = prefs.getBoolean(SMART_QUOTES, false)
        set(value) { prefs.edit().putBoolean(SMART_QUOTES, value).apply() }
    /** Labs › Keyboard › Delete swiped words letter by letter: delete right after a swipe removes one letter
     * instead of taking the word back, as iPhone Hex's experiment (#2323). Off by default. */
    var swipeDeleteLetters: Boolean
        get() = prefs.getBoolean(SWIPE_DELETE_LETTERS, false)
        set(value) { prefs.edit().putBoolean(SWIPE_DELETE_LETTERS, value).apply() }
    /** Labs › Keyboard › Delete words when held: a held Delete removes whole words, slowly at first and faster the
     * longer it is held ([ly.anoma.hex.keyboard.HeldDeleteWords]), as SwiftKey's does (#3007). Off by default. */
    var deleteWords: Boolean
        get() = prefs.getBoolean(DELETE_WORDS, false)
        set(value) { prefs.edit().putBoolean(DELETE_WORDS, value).apply() }
    /** Labs › Keyboard › Delete words when held › Initial delay: the gap after the first word, in ms (#3032). Kept
     * while the lab is off. */
    var deleteWordsDelay: Int
        get() = HeldDeleteWords.clampDelay(prefs.getInt(DELETE_WORDS_DELAY, HeldDeleteWords.FIRST_GAP))
        set(value) { prefs.edit().putInt(DELETE_WORDS_DELAY, HeldDeleteWords.clampDelay(value)).apply() }
    /** Labs › Keyboard › Delete words when held › Acceleration: how much shorter each next gap is, in % (#3032). Kept
     * while the lab is off. */
    var deleteWordsSpeedup: Int
        get() = HeldDeleteWords.clampSpeedup(prefs.getInt(DELETE_WORDS_SPEEDUP, HeldDeleteWords.SPEEDUP))
        set(value) { prefs.edit().putInt(DELETE_WORDS_SPEEDUP, HeldDeleteWords.clampSpeedup(value)).apply() }
    /** Labs › Keyboard › Hold space to move the cursor (#2963), read as [holdSpace]'s choice while none was made, so
     * someone who turned it on keeps the trackpad. The choice below has its row now. */
    private val legacyHoldSpaceCursor: Boolean
        get() = prefs.getBoolean(SPACE_HOLD_CURSOR, false)
    /** Labs › Keyboard › Arabic layout: العربية's keys join Keyboard › Keyboard layout (Arabic types as tapped, with
     * no typing model, as Русский does). Off by default; the chosen layout is kept while it is off. */
    var arabicLayout: Boolean
        get() = prefs.getBoolean(ARABIC_LAYOUT, false)
        set(value) { prefs.edit().putBoolean(ARABIC_LAYOUT, value).apply() }
    /** Labs › Keyboard › Korean layout: 한국어's 두벌식 keys join Keyboard › Keyboard layout, their jamo composed into
     * syllables as typed, with no typing model. Off by default; the chosen layout is kept while it is off. */
    var koreanLayout: Boolean
        get() = prefs.getBoolean(KOREAN_LAYOUT, false)
        set(value) { prefs.edit().putBoolean(KOREAN_LAYOUT, value).apply() }
    /** The layout pinned in Keyboard › Keyboard layout, unless it is a Labs one whose switch is off: it stays saved,
     * so turning the lab back on restores it. */
    val pinnedLayout: Spoken?
        get() = layout?.takeIf { it in Spoken.available(arabicLayout, koreanLayout) }
    /** Labs › Keyboard › SwiftKey words: the words imported from another keyboard's export ([ImportedWords])
     * join your own words in suggestions. Off by default; the imported list stays on the phone while off. */
    var importedWords: Boolean
        get() = prefs.getBoolean(USE_IMPORTED_WORDS, false)
        set(value) { prefs.edit().putBoolean(USE_IMPORTED_WORDS, value).apply() }
    /** Labs › Keyboard › Punctuation after autocorrect: a clause mark typed right after an autocorrection or a text
     * replacement on space takes the space it typed, as one does after a pick (#2813). Off by default. */
    var marksTakeFixSpace: Boolean
        get() = prefs.getBoolean(MARKS_TAKE_FIX_SPACE, false)
        set(value) { prefs.edit().putBoolean(MARKS_TAKE_FIX_SPACE, value).apply() }
    /** Labs › Keyboard › Space after punctuation: outside URL fields, a clause mark that takes a pick's space (or, with
     * Punctuation after autocorrect, a fix's) puts it back after itself ("here", ",", gives "here, "), and a space typed
     * straight after is swallowed as one after a pick is (#3000). Off by default. */
    var marksKeepSpace: Boolean
        get() = prefs.getBoolean(MARKS_KEEP_SPACE, false)
        set(value) { prefs.edit().putBoolean(MARKS_KEEP_SPACE, value).apply() }
    /** Labs › Keyboard › Click when a hold opens: with Haptics on, a held key plays a key press's click the moment its
     * symbols or accents open (#3006). Off by default. */
    var holdClick: Boolean
        get() = prefs.getBoolean(HOLD_CLICK, false)
        set(value) { prefs.edit().putBoolean(HOLD_CLICK, value).apply() }
    /** Labs › Keyboard › Tick while sliding: with Haptics on, a space bar slide (or the Hold space trackpad) ticks for
     * each character the cursor moves, and a Delete slide for each word its selection gains or loses (#3453). Off by default. */
    var slideTicks: Boolean
        get() = prefs.getBoolean(SLIDE_TICKS, false)
        set(value) { prefs.edit().putBoolean(SLIDE_TICKS, value).apply() }
    /** Labs › Keyboard › Closing quotes take the space: a " or ” typed while a quote is open in the paragraph takes
     * the space before it, however it got there (#3001). Off by default. */
    var closingQuoteTakesSpace: Boolean
        get() = prefs.getBoolean(CLOSING_QUOTE_TAKES_SPACE, false)
        set(value) { prefs.edit().putBoolean(CLOSING_QUOTE_TAKES_SPACE, value).apply() }
    /** Labs › Keyboard › SwiftKey layout: Microsoft SwiftKey's held letter symbols, bottom row (emoji before the
     * comma), one-row held period with flicks, a held comma that dictates, and its 123 and {&= pages (#3021). Off by
     * default. */
    var swiftKeyLayout: Boolean
        get() = prefs.getBoolean(SWIFTKEY_LAYOUT, false)
        set(value) { prefs.edit().putBoolean(SWIFTKEY_LAYOUT, value).apply() }
    /** Labs › Keyboard › Compact German layout: German QWERTZ without the ü, ö and ä keys, which a, o and u hold
     * first instead (#3039). Off by default. */
    var compactGerman: Boolean
        get() = prefs.getBoolean(COMPACT_GERMAN, false)
        set(value) { prefs.edit().putBoolean(COMPACT_GERMAN, value).apply() }
    /** Labs › Keyboard › Pinyin: Chinese typed as pinyin, picked from the strip, switched to with a flick of the space bar or the Hex menu. Off by default. */
    var pinyin: Boolean
        get() = prefs.getBoolean(PINYIN, false)
        set(value) { prefs.edit().putBoolean(PINYIN, value).apply() }
    /** Whether the keys type pinyin now (the Hex menu's Keyboard: 拼音) rather than English; kept for the next field. */
    var pinyinOn: Boolean
        get() = prefs.getBoolean(PINYIN_ON, false)
        set(value) { prefs.edit().putBoolean(PINYIN_ON, value).apply() }
    /** Labs › Keyboard › Pinyin › Characters: Traditional rather than Simplified. */
    var pinyinTraditional: Boolean
        get() = prefs.getBoolean(PINYIN_TRADITIONAL, false)
        set(value) { prefs.edit().putBoolean(PINYIN_TRADITIONAL, value).apply() }
    /** Labs › Keyboard › Hungarian QWERTY layout: Magyar's letters on QWERTY (iPhone Hex's "QWERTY – Magyar") instead of
     * the standard Hungarian QWERTZ, with the same held accents. Off by default. */
    var hungarianQwerty: Boolean
        get() = prefs.getBoolean(HUNGARIAN_QWERTY, false)
        set(value) { prefs.edit().putBoolean(HUNGARIAN_QWERTY, value).apply() }
    /** Labs › Keyboard › Learn new words: a spelling no dictionary knows that you keep as typed (its chip tapped over a
     * correction, or the correction undone) joins Android's personal dictionary ([LearnedWords], #3020). Off by default. */
    var learnWords: Boolean
        get() = prefs.getBoolean(LEARN_WORDS, false)
        set(value) { prefs.edit().putBoolean(LEARN_WORDS, value).apply() }
    /** Labs › Keyboard › More suggestions: the strip scrolls right to more words past its three slots. Off by default. */
    var moreSuggestions: Boolean
        get() = prefs.getBoolean(MORE_SUGGESTIONS, false)
        set(value) { prefs.edit().putBoolean(MORE_SUGGESTIONS, value).apply() }
    /** Labs › Keyboard › Adaptive touch: the decoder reads taps with your own key centres once it has learned them
     * ([AdaptiveTouch], kept by [AdaptiveTouchStore]). Off by default. */
    var adaptiveTouch: Boolean
        get() = prefs.getBoolean(ADAPTIVE_TOUCH, false)
        set(value) { prefs.edit().putBoolean(ADAPTIVE_TOUCH, value).apply() }
    /** Labs › Keyboard › Neural autocorrect: English words are corrected with a small language model reading the
     * text before them ([NeuralAutocorrect]), once its download is in. Off by default. */
    var neuralAutocorrect: Boolean
        get() = prefs.getBoolean(NEURAL_AUTOCORRECT, false)
        set(value) { prefs.edit().putBoolean(NEURAL_AUTOCORRECT, value).apply() }
    /** Labs › Keyboard › Neural autocorrect › Model: a model copied onto the phone ([NeuralModels]) to use instead of the
     * downloaded one; empty for the downloaded one. */
    var neuralModel: String
        get() = prefs.getString(NEURAL_MODEL, "").orEmpty()
        set(value) { prefs.edit().putString(NEURAL_MODEL, value).apply() }
    /** How long space waits for Neural autocorrect's model before the word pairs decide, in ms. Not in Settings. */
    val neuralBudget: Int get() = prefs.getInt(NEURAL_BUDGET, NEURAL_BUDGET_DEFAULT).coerceIn(5, 5000)
    /** Labs › Keyboard › Looser fast taps: a tap that comes quickly after the last key is read with a wider spread
     * ([FastTaps], #3232). Off by default. */
    var fastTaps: Boolean
        get() = prefs.getBoolean(FAST_TAPS, false)
        set(value) { prefs.edit().putBoolean(FAST_TAPS, value).apply() }
    /** How much wider Looser fast taps reads the fastest taps, as it tuned itself on this phone (0…0.8). */
    var fastTapsGain: Double
        get() = prefs.getFloat(FAST_TAPS_GAIN, FastTaps.START_GAIN.toFloat()).toDouble()
        set(value) { prefs.edit().putFloat(FAST_TAPS_GAIN, value.toFloat()).apply() }
    /** Forgets what Looser fast taps tuned: the gain starts again at [FastTaps.START_GAIN], and nothing is kept. */
    fun forgetFastTapsGain() { prefs.edit().remove(FAST_TAPS_GAIN).apply() }
    /** Labs › Keyboard › Letters over the space bar as spaces: several taps on the bottom row's lower half over the space
     * bar in one word, and one ending it, read as the spaces the thumb missed ([SpatialDecoder.decide], #3233). Off by
     * default. */
    var letterSpaces: Boolean
        get() = prefs.getBoolean(LETTER_SPACES, false)
        set(value) { prefs.edit().putBoolean(LETTER_SPACES, value).apply() }
    /** Labs › Keyboard › Whole word one key off: a spelling no dictionary knows is also read with all its taps moved by
     * one key ([ShiftedHand], #3378). Off by default. */
    var shiftedWords: Boolean
        get() = prefs.getBoolean(SHIFTED_WORDS, false)
        set(value) { prefs.edit().putBoolean(SHIFTED_WORDS, value).apply() }
    /** Labs › Keyboard › Clipboard history: the last texts copied, kept on this phone and offered in the Hex menu
     * ([ly.anoma.hex.keyboard.ClipboardHistory]). Off by default; off, the clipboard is never read for it. */
    var clipboardHistory: Boolean
        get() = prefs.getBoolean(CLIPBOARD_HISTORY, false)
        set(value) { prefs.edit().putBoolean(CLIPBOARD_HISTORY, value).apply() }
    /** Labs › Keyboard › Space after a comma: a comma, ?, ! or : typed right after a word puts a space after itself. */
    var wordMarkSpace: Boolean
        get() = prefs.getBoolean(WORD_MARK_SPACE, false)
        set(value) { prefs.edit().putBoolean(WORD_MARK_SPACE, value).apply() }
    /** Labs › Keyboard › Your email addresses: in a field the app marks as an email address's, the strip offers the
     * saved addresses that what is typed starts ([ly.anoma.hex.keyboard.EmailAddresses]). Off by default; off, the
     * list stays saved but nothing shows it in the keyboard. */
    var emailSuggestions: Boolean
        get() = prefs.getBoolean(EMAIL_SUGGESTIONS, false)
        set(value) { prefs.edit().putBoolean(EMAIL_SUGGESTIONS, value).apply() }
    var emailAddresses: List<String>
        get() = ly.anoma.hex.keyboard.EmailAddresses.decode(prefs.getString(EMAIL_ADDRESSES, null))
        set(value) { prefs.edit().putString(EMAIL_ADDRESSES, ly.anoma.hex.keyboard.EmailAddresses.encode(value)).apply() }
    /** Labs › Keyboard › Macros: saved texts pasted from the strip's Macros tool (with Keyboard tools) or the Hex menu
     * ([ly.anoma.hex.keyboard.Macros]). Off by default; off, the list stays saved but nothing shows it in the keyboard. */
    var macros: Boolean
        get() = prefs.getBoolean(MACROS, false)
        set(value) { prefs.edit().putBoolean(MACROS, value).apply() }
    /** The macros themselves, in the person's order, edited in Labs › Keyboard › Macros. */
    var macroList: List<ly.anoma.hex.keyboard.Macro>
        get() = ly.anoma.hex.keyboard.Macros.decode(prefs.getString(MACRO_LIST, null))
        set(value) { prefs.edit().putString(MACRO_LIST, ly.anoma.hex.keyboard.Macros.encode(value)).apply() }
    /** Labs › Keyboard › Stickers: a sticker key in the emoji panel and a Stickers row in the Hex menu, for the images
     * kept by [ly.anoma.hex.stickers.Stickers]. Off by default; off, they stay kept but nothing shows them. */
    var stickers: Boolean
        get() = prefs.getBoolean(STICKERS, false)
        set(value) { prefs.edit().putBoolean(STICKERS, value).apply() }
    /** Labs › Keyboard › Stickers › Save copied stickers: a copied image with a see-through background is kept as it is
     * copied. Off by default, and it does nothing while Stickers is off. */
    var stickersFromCopies: Boolean
        get() = prefs.getBoolean(STICKERS_FROM_COPIES, false)
        set(value) { prefs.edit().putBoolean(STICKERS_FROM_COPIES, value).apply() }
    /** Labs › Keyboard › Offer what I just copied: with Clipboard history and Keyboard tools on, the text copied in the
     * last 2 minutes shows once as a chip in the tools' place ([ly.anoma.hex.keyboard.JustCopied], #3188). Off by default. */
    var offerCopied: Boolean
        get() = prefs.getBoolean(OFFER_COPIED, false)
        set(value) { prefs.edit().putBoolean(OFFER_COPIED, value).apply() }
    /** Labs › Keyboard › Clipboard keys: Copy, Paste and Clipboard icons beside the Hex key while the strip is idle
     * ([ly.anoma.hex.keyboard.ClipboardKeys], #4353). Off by default. */
    var clipboardKeys: Boolean
        get() = prefs.getBoolean(CLIPBOARD_KEYS, false)
        set(value) { prefs.edit().putBoolean(CLIPBOARD_KEYS, value).apply() }
    /** Labs › Keyboard › Password manager suggestions: Android's inline autofill suggestions in the
     * strip, off by default. Hex shows the service's own chips and never reads them. */
    var passwordManagerSuggestions: Boolean
        get() = prefs.getBoolean(PASSWORD_MANAGER_SUGGESTIONS, false)
        set(value) { prefs.edit().putBoolean(PASSWORD_MANAGER_SUGGESTIONS, value).apply() }
    /** Labs › Keyboard › Hex key on the left: the strip's Hex key, ✕ and the recording bar at its left end instead
     * of its right, for the other hand (#2800). Off by default. */
    var hexKeyLeft: Boolean
        get() = prefs.getBoolean(HEX_KEY_LEFT, false)
        set(value) { prefs.edit().putBoolean(HEX_KEY_LEFT, value).apply() }
    /** Labs › Keyboard › Show when Hex isn't learning: a small incognito mark beside the Hex menu key in a field that asks
     * not to be learned from (IME_FLAG_NO_PERSONALIZED_LEARNING, as browsers' private tabs set). Off by default. */
    var privateFieldIcon: Boolean
        get() = prefs.getBoolean(PRIVATE_FIELD_ICON, false)
        set(value) { prefs.edit().putBoolean(PRIVATE_FIELD_ICON, value).apply() }
    /** Labs › Keyboard › Hold space: what a still hold of the space bar does ([HoldSpace]). Its slide to move the
     * cursor, and a press that types its space, are unchanged. Change language until another is chosen, which is the
     * lab off; the older Hold space to move the cursor switch (on: Move the cursor) stands while none was. */
    var holdSpace: HoldSpace
        get() = HoldSpace.of(prefs.getString(HOLD_SPACE, null), legacyHoldSpaceCursor)
        set(value) { prefs.edit().putString(HOLD_SPACE, value.key).apply() }
    /** Labs › Keyboard › Volume in the Hex menu: a Volume row that opens Android's own volume panel (#2868).
     * Off by default. */
    var volumeInMenu: Boolean
        get() = prefs.getBoolean(VOLUME_IN_MENU, false)
        set(value) { prefs.edit().putBoolean(VOLUME_IN_MENU, value).apply() }
    /** Labs › Keyboard › Recent languages first: the Hex menu's Language page lists the languages last picked there
     * first, after Automatic (#3603). Off by default. */
    var recentLanguagesFirst: Boolean
        get() = prefs.getBoolean(RECENT_LANGUAGES_FIRST, false)
        set(value) { prefs.edit().putBoolean(RECENT_LANGUAGES_FIRST, value).apply() }
    /** Labs › Keyboard › Key click volume: the key click at [keyClickPercent] instead of the phone's own level (#3005).
     * Off by default. */
    var keyClickVolume: Boolean
        get() = prefs.getBoolean(KEY_CLICK_VOLUME, false)
        set(value) { prefs.edit().putBoolean(KEY_CLICK_VOLUME, value).apply() }
    /** Labs › Keyboard › Key click volume's slider, [KeyClick.MIN]–[KeyClick.MAX]%; kept while the lab is off. */
    var keyClickPercent: Int
        get() = KeyClick.clamp(prefs.getInt(KEY_CLICK_PERCENT, KeyClick.DEFAULT))
        set(value) { prefs.edit().putInt(KEY_CLICK_PERCENT, KeyClick.clamp(value)).apply() }
    /** Labs › Keyboard › Silent keys: the keys play no click at all, while haptics and dictation sounds stay (#4357).
     * Off by default. */
    var silentKeys: Boolean
        get() = prefs.getBoolean(SILENT_KEYS, false)
        set(value) { prefs.edit().putBoolean(SILENT_KEYS, value).apply() }
    /** The percent the keys click at, [KeyClick.SILENT] for none (Silent keys), or null for the phone's own level. */
    val clickPercent: Int? get() = when {
        silentKeys -> KeyClick.SILENT
        keyClickVolume -> keyClickPercent
        else -> null
    }
    /** Labs › Keyboard › Keypress vibration strength: typing taps at [keyVibrationPercent] of the vibrator's range
     * instead of its default tap, on phones with amplitude control (#3319). Off by default. */
    var keyVibration: Boolean
        get() = prefs.getBoolean(KEY_VIBRATION, false)
        set(value) { prefs.edit().putBoolean(KEY_VIBRATION, value).apply() }
    /** Labs › Keyboard › Keypress vibration strength's slider, [KeyVibration.MIN]–[KeyVibration.MAX]%; kept while
     * the lab is off. */
    var keyVibrationPercent: Int
        get() = KeyVibration.clamp(prefs.getInt(KEY_VIBRATION_PERCENT, KeyVibration.DEFAULT))
        set(value) { prefs.edit().putInt(KEY_VIBRATION_PERCENT, KeyVibration.clamp(value)).apply() }
    /** The percent typing taps play at, or null for the usual tap (the lab off). */
    val vibrationPercent: Int? get() = if (keyVibration) keyVibrationPercent else null
    /** Labs › Keyboard › Voice-only mode: a "voice" subtype other keyboards switch to for dictation
     * alone, off by default. */
    var voiceOnly: Boolean
        get() = prefs.getBoolean(VOICE_ONLY, false)
        set(value) { prefs.edit().putBoolean(VOICE_ONLY, value).apply() }
    /** Labs › Keyboard › Voice bar from the Hex menu: the Hex menu's Voice only collapses the keys into a dictation
     * bar in the same field, and its Show keyboard brings them back (#2869). Off by default. */
    var voiceBarFromMenu: Boolean
        get() = prefs.getBoolean(VOICE_BAR_FROM_MENU, false)
        set(value) { prefs.edit().putBoolean(VOICE_BAR_FROM_MENU, value).apply() }
    /** Labs › Keyboard › Open as the voice bar: with Voice bar from the Hex menu on, each showing of the keyboard starts
     * as the dictation bar, and Show keyboard brings the keys back until it closes (#3578). Off by default. */
    var voiceBarFirst: Boolean
        get() = prefs.getBoolean(VOICE_BAR_FIRST, false)
        set(value) { prefs.edit().putBoolean(VOICE_BAR_FIRST, value).apply() }
    /** Settings › Keyboard › Height: Normal until another step is chosen. */
    var height: KeyboardHeight
        get() = KeyboardHeight.of(prefs.getString(HEIGHT, null))
        set(value) { prefs.edit().putString(HEIGHT, value.key).apply() }
    /** Labs › Keyboard › Custom height: the rows at [customHeightPercent] of Normal's step instead of [height]'s (#4077).
     * Off by default. */
    var customHeight: Boolean
        get() = prefs.getBoolean(CUSTOM_HEIGHT, false)
        set(value) { prefs.edit().putBoolean(CUSTOM_HEIGHT, value).apply() }
    /** Labs › Keyboard › Custom height's slider, [CustomHeight.MIN]–[CustomHeight.MAX]%: the chosen [height]'s until it
     * is moved, and kept while the lab is off. */
    var customHeightPercent: Int
        get() = CustomHeight.clamp(prefs.getInt(CUSTOM_HEIGHT_PERCENT, height.percent))
        set(value) { prefs.edit().putInt(CUSTOM_HEIGHT_PERCENT, CustomHeight.clamp(value)).apply() }
    /** The rows' step as a share of Normal's: [height]'s, or the slider's with the lab on. */
    val heightShare: Float get() = if (customHeight) customHeightPercent / 100f else height.share
    /** Labs › Keyboard › Number pad for card codes ([ly.anoma.hex.keyboard.CardCode]). Off by default. */
    var cardCodePad: Boolean
        get() = prefs.getBoolean(CARD_CODE_PAD, false)
        set(value) { prefs.edit().putBoolean(CARD_CODE_PAD, value).apply() }
    /** Labs › Keyboard › Number row slips: a number-row digit typed with letters joins the word, so autocorrect can read it
     * as the letter under it ("6et": "yet"). Off by default. */
    var digitSlips: Boolean
        get() = prefs.getBoolean(DIGIT_SLIPS, false)
        set(value) { prefs.edit().putBoolean(DIGIT_SLIPS, value).apply() }
    /** Labs › Keyboard › Hex button beside the keys: a big Hex key in the space Keyboard width leaves. Off by default. */
    var hexBeside: Boolean
        get() = prefs.getBoolean(HEX_BESIDE, false)
        set(value) { prefs.edit().putBoolean(HEX_BESIDE, value).apply() }
    /** Labs › Keyboard › Slide to cancel ([ly.anoma.hex.keyboard.HoldSlide]): while the Hex key is held to talk it grows,
     * and sliding it away discards the dictation. Off by default. */
    var slideCancel: Boolean
        get() = prefs.getBoolean(SLIDE_CANCEL, false)
        set(value) { prefs.edit().putBoolean(SLIDE_CANCEL, value).apply() }
    /** Labs › Keyboard › Words fix themselves as you type ([LiveWordDecoder]): the word being typed is read again as a whole
     * after every letter, so a slip corrects itself before space. Off by default. */
    var liveWords: Boolean
        get() = prefs.getBoolean(LIVE_WORDS, false)
        set(value) { prefs.edit().putBoolean(LIVE_WORDS, value).apply() }
    /** Labs › Keyboard › Typing heat ([ly.anoma.hex.keyboard.TypingHeat]): a fire behind the keys that rises as you
     * type faster. Off by default. */
    var typingHeat: Boolean
        get() = prefs.getBoolean(TYPING_HEAT, false)
        set(value) { prefs.edit().putBoolean(TYPING_HEAT, value).apply() }
    /** Typing heat's one memory: your usual pace, in keys a second. */
    var usualPace: Double
        get() = prefs.getFloat(USUAL_PACE, ly.anoma.hex.keyboard.TypingHeat.START.toFloat()).toDouble()
        set(value) { prefs.edit().putFloat(USUAL_PACE, value.toFloat()).apply() }
    /** Labs › Keyboard › Voice bars across the keyboard: while Hex records, dot bars in the keys' place. Off by default. */
    var voiceBars: Boolean
        get() = prefs.getBoolean(VOICE_BARS, false)
        set(value) { prefs.edit().putBoolean(VOICE_BARS, value).apply() }
    /** Labs › Keyboard › Hold ?123 for the number pad: held for the hold delay on the letters, ?123 opens the symbol page's
     * 10-key pad. Off by default. */
    var holdNumberPad: Boolean
        get() = prefs.getBoolean(HOLD_NUMBER_PAD, false)
        set(value) { prefs.edit().putBoolean(HOLD_NUMBER_PAD, value).apply() }
    /** Labs › Keyboard › Middle gap: Off (the keys side by side, as always) until a gap is chosen. */
    var keyGap: ly.anoma.hex.keyboard.KeyGap
        get() = ly.anoma.hex.keyboard.KeyGap.of(prefs.all[KEY_GAP] as? String)
        set(value) { prefs.edit().putString(KEY_GAP, value.key).apply() }
    /** Labs › Keyboard › Keyboard width: Full (the whole width, as always) until another width is chosen. */
    var keyboardWidth: ly.anoma.hex.keyboard.KeyboardWidth
        get() = ly.anoma.hex.keyboard.KeyboardWidth.of(prefs.all[KEYBOARD_WIDTH] as? String)
        set(value) { prefs.edit().putString(KEYBOARD_WIDTH, value.key).apply() }
    /** Labs › Keyboard › Hold delay: Default (today's timing) until another step is chosen. */
    var holdDelay: HoldDelay
        // This fork's own Hold delay saved milliseconds under the same key: that reads as Default, not a crash.
        get() = HoldDelay.of(prefs.all[HOLD_DELAY] as? String)
        set(value) { prefs.edit().putString(HOLD_DELAY, value.key).apply() }
    /** Labs › Keyboard › Hold delay › Custom's slider, [HoldDelay.CUSTOM_MIN]–[HoldDelay.CUSTOM_MAX] ms (#4070); kept
     * while another step is chosen. */
    var holdDelayCustom: Int
        get() = HoldDelay.clampCustom(prefs.getInt(HOLD_DELAY_CUSTOM, HoldDelay.Custom.millis.toInt()))
        set(value) { prefs.edit().putInt(HOLD_DELAY_CUSTOM, HoldDelay.clampCustom(value)).apply() }
    /** How long a key is held before its accents or symbols show, at the chosen [holdDelay]. */
    val holdKeysMillis: Long get() = holdDelay.keys(holdDelayCustom)
    /** How long the space bar is held before its hold acts, from Android's [system] touch-and-hold delay. */
    fun holdSpaceMillis(system: Long): Long = holdDelay.space(system, holdDelayCustom)
    /** Labs › Keyboard › Key colors: the keys in [keyColor]'s colours, off by default. */
    var keyColors: Boolean
        get() = prefs.getBoolean(KEY_COLORS, false)
        set(value) { prefs.edit().putBoolean(KEY_COLORS, value).apply() }
    /** Labs › Keyboard › Key colors › Color: Automatic until a theme is chosen; kept while the lab is off. */
    var keyColor: KeyColor
        get() = KeyColor.of(prefs.getString(KEY_COLOR, null))
        set(value) { prefs.edit().putString(KEY_COLOR, value.key).apply() }
    /** The colours the keys are drawn in: [keyColor] while the lab is on, else Automatic. */
    val drawnKeyColor get() = if (keyColors) keyColor else KeyColor.Automatic
    /** Labs › Keyboard › Hardware keyboard: with a Bluetooth or USB keyboard attached, Hex keeps a strip with the mic
     * and the suggestions instead of letting Android hide the whole input view, and reads the physical keys' typing
     * through its own autocorrect ([ly.anoma.hex.keyboard.HardwareKeyboard]). Off by default; off, no physical key is
     * read and the input view is Android's to hide. */
    var hardwareKeyboard: Boolean
        get() = prefs.getBoolean(HARDWARE_KEYBOARD, false)
        set(value) { prefs.edit().putBoolean(HARDWARE_KEYBOARD, value).apply() }
    /** Labs › Keyboard › Hardware keyboard › Dictation shortcut (#4262): the physical keyboard's chord that starts and
     * stops a dictation, Ctrl+Space until another is picked; kept while the lab is off. */
    var hardwareShortcut: HardwareShortcut
        get() = HardwareShortcut.of(prefs.getString(HARDWARE_SHORTCUT, null))
        set(value) { prefs.edit().putString(HARDWARE_SHORTCUT, value.key).apply() }
    /** Labs › Keyboard › Hardware keyboard › Hold the shortcut to talk (#4262): a dictation the shortcut started while
     * held past the hold delay finishes when it is let go; a tap still leaves it hands-free. Off by default. */
    var hardwareShortcutHold: Boolean
        get() = prefs.getBoolean(HARDWARE_SHORTCUT_HOLD, false)
        set(value) { prefs.edit().putBoolean(HARDWARE_SHORTCUT_HOLD, value).apply() }
    /** Labs › Keyboard › Test keyboard on Home: the practice field moves from Keyboard to Home (#2801). Off by default. */
    var testKeyboardOnHome: Boolean
        get() = prefs.getBoolean(TEST_KEYBOARD_ON_HOME, false)
        set(value) { prefs.edit().putBoolean(TEST_KEYBOARD_ON_HOME, value).apply() }

    // Remember only explicit rejection of this exact pair in this language; never save typed text.
    private fun pair(language: String, original: String, replacement: String): String {
        // A smart apostrophe counts as the straight one it replaces, so rejecting a fix twice still
        // blocks it when the keyboard inserts the fix's curly spelling.
        val bytes = (language + "\u0000" + original.lowercase(Locale.ROOT).replace('\u2019', '\'') + "\u0000" +
            replacement.lowercase(Locale.ROOT).replace('\u2019', '\'')).toByteArray()
        return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes))
    }
    fun blocked(language: String, original: String, replacement: String) =
        prefs.getInt(pair(language, original, replacement), 0) >= 2
    fun undo(language: String, original: String, replacement: String) {
        val key = pair(language, original, replacement)
        prefs.edit().putInt(key, (prefs.getInt(key, 0) + 1).coerceAtMost(2)).apply()
    }
    companion object {
        const val SUGGEST_SWEAR_WORDS = "suggestSwearWords"
        const val NUMBER_ROW = "numberRow"
        const val SNUG_BOTTOM = "snugBottom"
        const val LOCAL_CURRENCY = "localCurrency"
        const val EMOJI_SUGGESTIONS = "emojiSuggestions"
        const val EMOJI_SEARCH = "emojiSearch"
        const val EMOJI_SHORTCODES = "emojiShortcodes"
        const val TYPING_LOG = "typingLog"
        const val SHIFT_RECASES = "shiftRecases"
        const val EMOJI_FAVOURITES = "emojiFavourites"
        const val PINNED_EMOJI = "pinnedEmoji"
        const val KEYBOARD_TOOLS = "keyboardTools"
        const val TOOLS_BETWEEN_WORDS = "toolsBetweenWords"
        const val SMART_QUOTES = "smartQuotes"
        const val SWIPE_DELETE_LETTERS = "swipeDeleteLetters"
        const val DELETE_WORDS = "deleteWords"
        const val DELETE_WORDS_DELAY = "deleteWordsDelay"
        const val DELETE_WORDS_SPEEDUP = "deleteWordsSpeedup"
        const val SPACE_HOLD_CURSOR = "spaceHoldCursor"
        const val MARKS_TAKE_FIX_SPACE = "marksTakeFixSpace"
        const val MARKS_KEEP_SPACE = "marksKeepSpace"
        const val HOLD_CLICK = "holdClick"
        const val SLIDE_TICKS = "slideTicks"
        const val CLOSING_QUOTE_TAKES_SPACE = "closingQuoteTakesSpace"
        const val SWIFTKEY_LAYOUT = "swiftKeyLayout"
        const val COMPACT_GERMAN = "compactGerman"
        const val PINYIN = "pinyin"
        const val PINYIN_ON = "pinyinOn"
        const val PINYIN_TRADITIONAL = "pinyinTraditional"
        const val HUNGARIAN_QWERTY = "hungarianQwerty"
        const val ARABIC_LAYOUT = "arabicLayout"
        const val KOREAN_LAYOUT = "koreanLayout"
        const val LEARN_WORDS = "learnWords"
        const val MORE_SUGGESTIONS = "moreSuggestions"
        const val ADAPTIVE_TOUCH = "adaptiveTouch"
        const val NEURAL_AUTOCORRECT = "neuralAutocorrect"
        const val NEURAL_BUDGET = "neuralBudget"
        const val NEURAL_MODEL = "neuralModel"
        const val NEURAL_BUDGET_DEFAULT = 90
        const val FAST_TAPS = "fastTaps"
        const val FAST_TAPS_GAIN = "fastTapsGain"
        const val LETTER_SPACES = "letterSpaces"
        const val SHIFTED_WORDS = "shiftedWords"
        const val USE_IMPORTED_WORDS = "importedWords"
        /** A counter [ImportedWords] bumps whenever the imported list changes, so the keyboard reads it again. */
        const val IMPORTED_WORDS = "importedWordsRevision"
        /** How many imported words are kept, saved with them. */
        const val IMPORTED_WORDS_COUNT = "importedWordsCount"
        const val PASSWORD_MANAGER_SUGGESTIONS = "passwordManagerSuggestions"
        const val CLIPBOARD_HISTORY = "clipboardHistory"
        const val OFFER_COPIED = "offerCopied"
        const val CLIPBOARD_KEYS = "clipboardKeys"
        const val MACROS = "macros"
        const val STICKERS = "stickers"
        const val STICKERS_FROM_COPIES = "stickers_from_copies"
        const val WORD_MARK_SPACE = "wordMarkSpace"
        const val EMAIL_SUGGESTIONS = "emailSuggestions"
        const val EMAIL_ADDRESSES = "emailAddresses"
        const val MACRO_LIST = "macroList"
        const val VOICE_ONLY = "voiceOnly"
        const val VOICE_BAR_FROM_MENU = "voiceBarFromMenu"
        const val VOICE_BAR_FIRST = "voiceBarFirst"
        const val HEIGHT = "keyboardHeight"
        const val CUSTOM_HEIGHT = "customKeyboardHeight"
        const val CUSTOM_HEIGHT_PERCENT = "customKeyboardHeightPercent"
        const val HOLD_DELAY = "holdDelay"
        const val HOLD_DELAY_CUSTOM = "holdDelayCustom"
        const val KEYBOARD_WIDTH = "keyboardWidth"
        const val KEY_GAP = "keyGap"
        const val CARD_CODE_PAD = "cardCodePad"
        const val HOLD_NUMBER_PAD = "holdNumberPad"
        const val DIGIT_SLIPS = "digitSlips"
        const val HEX_BESIDE = "hexBeside"
        const val VOICE_BARS = "voiceBars"
        const val LIVE_WORDS = "liveWords"
        const val TYPING_HEAT = "typingHeat"
        const val USUAL_PACE = "usualPace"
        const val SLIDE_CANCEL = "slideCancel"
        const val HEX_KEY_LEFT = "hexKeyLeft"
        const val PRIVATE_FIELD_ICON = "privateFieldIcon"
        const val HOLD_SPACE = "holdSpace"
        const val VOLUME_IN_MENU = "volumeInMenu"
        const val RECENT_LANGUAGES_FIRST = "recentLanguagesFirst"
        const val KEY_CLICK_VOLUME = "keyClickVolume"
        const val KEY_CLICK_PERCENT = "keyClickPercent"
        const val SILENT_KEYS = "silentKeys"
        const val KEY_VIBRATION = "keyVibration"
        const val KEY_VIBRATION_PERCENT = "keyVibrationPercent"
        const val KEY_COLORS = "keyColors"
        const val KEY_COLOR = "keyColor"
        const val HARDWARE_KEYBOARD = "hardwareKeyboard"
        const val HARDWARE_SHORTCUT = "hardwareShortcut"
        const val HARDWARE_SHORTCUT_HOLD = "hardwareShortcutHold"
        const val TEST_KEYBOARD_ON_HOME = "testKeyboardOnHome"
    }
}
