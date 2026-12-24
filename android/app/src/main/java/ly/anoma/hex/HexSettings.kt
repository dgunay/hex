package ly.anoma.hex

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlin.math.roundToInt
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ly.anoma.hex.keyboard.TypingLog
import ly.anoma.hex.diagnostics.DiagnosticsPage
import ly.anoma.hex.feedback.Feedback
import ly.anoma.hex.feedback.FeedbackForm
import ly.anoma.hex.keyboard.KeyColor
import ly.anoma.hex.keyboard.ClipboardHistory
import ly.anoma.hex.keyboard.hexClip
import ly.anoma.hex.keyboard.VoiceOnly
import ly.anoma.hex.keyboard.HoldDelay
import ly.anoma.hex.keyboard.KeyboardWidth
import ly.anoma.hex.keyboard.KeyGap
import ly.anoma.hex.keyboard.HoldSpace
import ly.anoma.hex.keyboard.KeyboardHeight
import ly.anoma.hex.speech.*
import ly.anoma.hex.typing.AdaptiveTouchModel
import ly.anoma.hex.typing.AdaptiveTouchStore
import ly.anoma.hex.typing.NeuralAutocorrect
import ly.anoma.hex.typing.NeuralModels
import ly.anoma.hex.typing.TypingPreferences
import ly.anoma.hex.updates.Updates
import ly.anoma.hex.words.ImportedWordsRows
import ly.anoma.hex.words.WordReplacementsPage
import ly.anoma.hex.words.WordsFilePage
import ly.anoma.hex.words.WordsRows
import ly.anoma.hex.words.WordsStore

private enum class Page(val title: Int) {
    Home(R.string.app_name), Dictation(R.string.settings_dictation), Keyboard(R.string.settings_keyboard), Privacy(R.string.settings_privacy),
    Labs(R.string.settings_labs),
    Language(R.string.settings_dictation_language), Layout(R.string.settings_keyboard_layout), Height(R.string.settings_keyboard_height),
    Styles(R.string.settings_style),
    Policy(R.string.settings_privacy_policy), Licences(R.string.settings_licences), Licence(R.string.settings_licences),
    Feedback(R.string.feedback_send_feedback), Diagnostics(R.string.diagnostics),
    Replacements(R.string.words_replacements), WordsFile(R.string.words_file), KeyColors(R.string.key_color),
    HoldDelays(R.string.hold_delay), Holds(R.string.hold_space), Sounds(R.string.dictation_sound),
    HardwareShortcuts(R.string.hardware_shortcut), Macros(R.string.macros), Stickers(R.string.stickers), Widths(R.string.keyboard_width), Gaps(R.string.key_gap), EmailAddresses(R.string.email_addresses_list);
    val parent get() = when (this) {
        Diagnostics, KeyColors, HoldDelays, Holds, Sounds, HardwareShortcuts, Macros, Stickers, EmailAddresses, Widths, Gaps -> Labs
        Language, Styles, Replacements, WordsFile -> Dictation
        Layout, Height -> Keyboard
        Policy, Licences -> Privacy
        Licence -> Licences
        else -> Home
    }
}

/** A dictation style's name, in the app and the keyboard's menu. */
internal val Style.label get() = when (this) {
    Style.Polished -> R.string.style_polished
    Style.Casual -> R.string.style_casual
    Style.Notes -> R.string.style_notes
    Style.Verbatim -> R.string.style_verbatim
}

/** A Settings › Keyboard › Height step's name, as Gboard names its keyboard heights. */
internal val KeyboardHeight.label get() = when (this) {
    KeyboardHeight.ExtraShort -> R.string.keyboard_height_extra_short
    KeyboardHeight.Short -> R.string.keyboard_height_short
    KeyboardHeight.MidShort -> R.string.keyboard_height_mid_short
    KeyboardHeight.Normal -> R.string.keyboard_height_normal
    KeyboardHeight.MidTall -> R.string.keyboard_height_mid_tall
    KeyboardHeight.Tall -> R.string.keyboard_height_tall
    KeyboardHeight.ExtraTall -> R.string.keyboard_height_extra_tall
}

/** A Labs › Keyboard › Middle gap step's name. */
internal val KeyGap.label get() = when (this) {
    KeyGap.Off -> R.string.key_gap_off
    KeyGap.Small -> R.string.key_gap_small
    KeyGap.Medium -> R.string.key_gap_medium
    KeyGap.Large -> R.string.key_gap_large
}

/** A Labs › Keyboard › Keyboard width step's name. */
internal val KeyboardWidth.label get() = when (this) {
    KeyboardWidth.Full -> R.string.keyboard_width_full
    KeyboardWidth.Narrow -> R.string.keyboard_width_narrow
    KeyboardWidth.Phone -> R.string.keyboard_width_phone
    KeyboardWidth.Wide -> R.string.keyboard_width_wide
    KeyboardWidth.Wider -> R.string.keyboard_width_wider
}

/** A Labs › Keyboard › Hold delay step's name. */
internal val HoldDelay.label get() = when (this) {
    HoldDelay.VeryShort -> R.string.hold_delay_very_short
    HoldDelay.Short -> R.string.hold_delay_short
    HoldDelay.Default -> R.string.hold_delay_default
    HoldDelay.Long -> R.string.hold_delay_long
    HoldDelay.Custom -> R.string.hold_delay_custom
}

/** A Labs › Keyboard › Hold space choice's name. */
internal val HoldSpace.label get() = when (this) {
    HoldSpace.Languages -> R.string.hold_space_languages
    HoldSpace.Cursor -> R.string.hold_space_cursor_choice
    HoldSpace.Dictation -> R.string.hold_space_dictation
}

/** A Labs › Keyboard › Hold space choice's line under its name. */
private val HoldSpace.detail get() = when (this) {
    HoldSpace.Languages -> R.string.hold_space_languages_detail
    HoldSpace.Cursor -> R.string.hold_space_cursor_detail_choice
    HoldSpace.Dictation -> R.string.hold_space_dictation_detail
}

/** Faster English dictation's download problem, on its Labs row and the Dictation page's line. */
private fun fastEnglishProblem(problem: ModelStore.Problem) = when (problem) {
    ModelStore.Problem.Connection -> R.string.fast_english_no_connection
    ModelStore.Problem.Space -> R.string.fast_english_no_space
    ModelStore.Problem.Server -> R.string.fast_english_stopped
}

/** Licence files the credits name, in the order they appear in assets/licenses. */
private fun licenceFiles(context: Context) =
    context.assets.list("licenses").orEmpty().filter { it != "credits.txt" }.sorted()

@Composable
internal fun HexSettings(setup: Setup, speech: SpeechPreferences, typing: TypingPreferences,
                         model: ModelStore.State, download: () -> Unit, phase: SpeechPhase, transcript: String,
                         notice: String?, dictate: () -> Unit, cancel: () -> Unit, clear: () -> Unit, setupPage: (Int) -> Unit,
                         systemSettings: () -> Unit, startPage: String? = null) {
    var page by rememberSaveable {
        mutableStateOf(when (startPage) {
            MainActivity.PAGE_KEYBOARD -> Page.Keyboard
            MainActivity.PAGE_MACROS -> Page.Macros
            MainActivity.PAGE_STICKERS -> Page.Stickers
            MainActivity.PAGE_DIAGNOSTICS -> if (BuildConfig.DIAGNOSTICS) Page.Diagnostics else Page.Home
            else -> Page.Home
        })
    }
    var licence by rememberSaveable { mutableStateOf("") }
    // Labs' search: what is typed in its field, kept while the person opens a lab's own page and comes back.
    var labsQuery by rememberSaveable { mutableStateOf("") }
    var practice by remember { mutableStateOf("") }
    val context = LocalContext.current
    // The activity and the IME write the same preferences.
    // Observe them even while trying the keyboard inside this page.
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val stores = listOf("speech", "typing", AdaptiveTouchStore.FILE, ModelChoiceStore.FILE).map { context.getSharedPreferences(it, Context.MODE_PRIVATE) }
        val changed = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        stores.forEach { it.registerOnSharedPreferenceChangeListener(changed) }
        onDispose { stores.forEach { it.unregisterOnSharedPreferenceChangeListener(changed) } }
    }
    val automatic = remember(revision, LocalConfiguration.current) { speech.spoken }
    // What Automatic dictates in: one language, or with Labs › Automatic listens for the language those it chooses among.
    val automaticChoices = remember(revision, LocalConfiguration.current) { speech.automaticCandidates }
    val listenForLanguage = remember(revision) { speech.listenForLanguage }
    val selectedLanguage = remember(revision) { speech.language }
    val listening = selectedLanguage == null && automaticChoices.size > 1
    val languageList = automaticChoices.joinToString(stringResource(R.string.language_list_separator)) { it.label }
    val selectedLayout = remember(revision) { typing.pinnedLayout }
    val height = remember(revision) { typing.height }
    // Labs › Keyboard › Custom height: its percent stands in for Height's step while it is on.
    val customHeight = remember(revision) { if (typing.customHeight) typing.customHeightPercent else null }
    val style = remember(revision) { speech.style }
    val translate = remember(revision) { speech.translation }
    val translatable = remember(revision, LocalConfiguration.current) { speech.translatable }
    val clean = remember(revision) { speech.clean }
    // Cleanup repairs English, Spanish, German, Norwegian and Indonesian. Automatic can choose among several:
    // one without rules is enough that a switch reading On would promise a cleanup nothing runs.
    val cleanAvailable = remember(revision, LocalConfiguration.current) {
        (if (selectedLanguage != null) listOf(selectedLanguage) else automaticChoices).all { SpokenCleanup.supports(it.code) }
    }
    val lowercase = remember(revision) { speech.lowercase }
    val endWithPeriod = remember(revision) { speech.endWithPeriod }
    val formatLists = remember(revision) { speech.formatLists }
    val spokenPunctuation = remember(revision) { speech.spokenPunctuation }
    val customVocabulary = remember(revision) { speech.customVocabulary }
    // An import or its Undo changes the terms under the editor, so it reloads them.
    val words = remember(context) { WordsStore(context) }
    val imports = remember(revision) { words.imports }
    var vocabularyDraft by remember(imports) { mutableStateOf(speech.vocabularyTerms.joinToString("\n")) }
    val signature = remember(revision) { speech.signature }
    val signatureSameLine = remember(revision) { speech.signatureSameLine }
    val fastEnglish = remember(revision) { speech.fastEnglish }
    val pickModel = remember(revision) { speech.pickModel }
    // Labs › Pick the English model for this phone chose faster English dictation, and nobody turned it off since.
    val chosenForPhone = remember(revision) { pickModel && !speech.fastEnglishOffByHand && ModelChoiceStore(context).state.decided }
    val learnFixes = remember(revision) { speech.learnFixes }
    val fixStore = remember(context) { DictationFixStore(context) }
    val learnedFixes = remember(revision, learnFixes) { if (learnFixes) fixStore.learned() else emptyList() }
    val disabledFixes = remember(revision, learnFixes) { if (learnFixes) fixStore.disabled() else emptySet() }
    // The lab off stops learning and applying, not the records already on the phone: Delete stays reachable.
    val storedFixes = remember(revision) { fixStore.hasRecords() }
    var forgetting by remember { mutableStateOf(false) }
    val english = ModelStore.english.state.collectAsState().value
    var signatureDraft by remember { mutableStateOf(speech.signatureText) }
    val emojiSuggestions = remember(revision) { typing.emojiSuggestions }
    val emojiSearch = remember(revision) { typing.emojiSearch }
    val emojiShortcodes = remember(revision) { typing.emojiShortcodes }
    val typingLog = remember(revision) { typing.typingLog }
    var typingLogBytes by remember { mutableLongStateOf(0L) }
    LaunchedEffect(page, revision) { if (page == Page.Labs) { TypingLog.attach(context); typingLogBytes = TypingLog.size() } }
    val emojiFavourites = remember(revision) { typing.emojiFavourites }
    val keyboardTools = remember(revision) { typing.keyboardTools }
    val toolsBetweenWords = remember(revision) { typing.toolsBetweenWords }
    val clipboardHistory = remember(revision) { typing.clipboardHistory }
    val offerCopied = remember(revision) { typing.offerCopied }
    val clipboardKeys = remember(revision) { typing.clipboardKeys }
    val macros = remember(revision) { typing.macros }
    val stickers = remember(revision) { typing.stickers }
    val stickersFromCopies = remember(revision) { typing.stickersFromCopies }
    val macroCount = remember(revision) { typing.macroList.size }
    val emailSuggestions = remember(revision) { typing.emailSuggestions }
    val emailCount = remember(revision) { typing.emailAddresses.size }
    val smartQuotes = remember(revision) { typing.smartQuotes }
    val swipeDeleteLetters = remember(revision) { typing.swipeDeleteLetters }
    val holdSpace = remember(revision) { typing.holdSpace }
    val marksTakeFixSpace = remember(revision) { typing.marksTakeFixSpace }
    val marksKeepSpace = remember(revision) { typing.marksKeepSpace }
    val wordMarkSpace = remember(revision) { typing.wordMarkSpace }
    val holdClick = remember(revision) { typing.holdClick }
    val slideTicks = remember(revision) { typing.slideTicks }
    val closingQuoteTakesSpace = remember(revision) { typing.closingQuoteTakesSpace }
    val swiftKeyLayout = remember(revision) { typing.swiftKeyLayout }
    val compactGerman = remember(revision) { typing.compactGerman }
    val pinyin = remember(revision) { typing.pinyin }
    val pinyinTraditional = remember(revision) { typing.pinyinTraditional }
    val hungarianQwerty = remember(revision) { typing.hungarianQwerty }
    val arabicLayout = remember(revision) { typing.arabicLayout }
    val koreanLayout = remember(revision) { typing.koreanLayout }
    val learnWords = remember(revision) { typing.learnWords }
    val moreSuggestions = remember(revision) { typing.moreSuggestions }
    val adaptiveTouch = remember(revision) { typing.adaptiveTouch }
    val fastTaps = remember(revision) { typing.fastTaps }
    val letterSpaces = remember(revision) { typing.letterSpaces }
    val shiftedWords = remember(revision) { typing.shiftedWords }
    // Labs › Keyboard › Adaptive touch: how far it has learned (labelled taps on one key plane, and whether any reads your
    // own centres), and whether the phone keeps averages, which Reset touch learning removes even with the lab off.
    val touchStatus = remember(revision, adaptiveTouch) {
        if (adaptiveTouch) AdaptiveTouchStore.get(context).let { it.taps to it.anyActive } else null
    }
    val touchStored = remember(revision) { AdaptiveTouchStore.stored(context) }
    var resettingTouch by remember { mutableStateOf(false) }
    val neuralOn = remember(revision) { typing.neuralAutocorrect }
    val neural = ModelStore.neural.state.collectAsState().value
    // Labs › Keyboard › Neural autocorrect: how long space has waited for the model, read again whenever the page is
    // shown, and the speed test's result once it has run.
    val neuralTiming = remember(revision, page) { NeuralAutocorrect.timing() }
    var neuralTest by remember { mutableStateOf<List<Long>?>(null) }
    var neuralModel by remember(revision) { mutableStateOf(typing.neuralModel) }
    var neuralTesting by remember { mutableStateOf(false) }
    val passwordManager = remember(revision) { typing.passwordManagerSuggestions }
    val voiceOnly = remember(revision) { typing.voiceOnly }
    val voiceBarFromMenu = remember(revision) { typing.voiceBarFromMenu }
    val voiceBarFirst = remember(revision) { typing.voiceBarFirst }
    val hexKeyLeft = remember(revision) { typing.hexKeyLeft }
    val privateFieldIcon = remember(revision) { typing.privateFieldIcon }
    val volumeInMenu = remember(revision) { typing.volumeInMenu }
    val recentLanguagesFirst = remember(revision) { typing.recentLanguagesFirst }
    // Labs › Dictate from Quick Settings is the tile service's enabled state, not a preference.
    var quickDictation by remember { mutableStateOf(QuickDictation.enabled(context)) }
    // Labs › Keyboard › Answer apps' speech requests is the speech activity's enabled state, not a preference.
    var speechRequests by remember { mutableStateOf(SpeechRequests.enabled(context)) }
    // Labs › Dictation › Speech recognizer for apps is the recognition service's enabled state, not a preference.
    var speechRecognizer by remember { mutableStateOf(SpeechRecognizerLab.enabled(context)) }
    val dictationSounds = remember(revision) { speech.dictationSounds }
    var phoneMicrophone by remember(revision) { mutableStateOf(speech.phoneMicrophone) }
    val soundSet = remember(revision) { speech.soundSet }
    val keyColors = remember(revision) { typing.keyColors }
    val keyColor = remember(revision) { typing.keyColor }
    val holdDelay = remember(revision) { typing.holdDelay }
    val keyboardWidth = remember(revision) { typing.keyboardWidth }
    val keyGap = remember(revision) { typing.keyGap }
    var cardCodePad by remember(revision) { mutableStateOf(typing.cardCodePad) }
    var holdNumberPad by remember(revision) { mutableStateOf(typing.holdNumberPad) }
    var digitSlips by remember(revision) { mutableStateOf(typing.digitSlips) }
    var hexBeside by remember(revision) { mutableStateOf(typing.hexBeside) }
    var voiceBars by remember(revision) { mutableStateOf(typing.voiceBars) }
    var liveWords by remember(revision) { mutableStateOf(typing.liveWords) }
    var typingHeat by remember(revision) { mutableStateOf(typing.typingHeat) }
    var slideCancel by remember(revision) { mutableStateOf(typing.slideCancel) }
    val testOnHome = remember(revision) { typing.testKeyboardOnHome }
    // A hidden field or leaving Labs shows the saved line again, never an unsaved draft.
    LaunchedEffect(page, signature) { if (page != Page.Labs || !signature) signatureDraft = speech.signatureText }
    LaunchedEffect(page, learnFixes) { if (page != Page.Labs || !learnFixes) forgetting = false }
    LaunchedEffect(page) { if (page != Page.Labs) resettingTouch = false }
    val autoCapitalize = remember(revision) { typing.autoCapitalize }
    val autocorrect = remember(revision) { typing.autocorrect }
    val swearWords = remember(revision) { typing.suggestSwearWords }
    val spatial = remember(revision) { typing.spatial }
    val swipe = remember(revision) { typing.swipe }
    val popups = remember(revision) { typing.popups }
    val haptics = remember(revision) { typing.haptics }
    val strongAutocorrect = remember(revision) { typing.strongAutocorrect }
    val letterSymbols = remember(revision) { typing.letterSymbols }
    val shiftRecases = remember(revision) { typing.shiftRecases }
    val numberRow = remember(revision) { typing.numberRow }
    val snugBottom = remember(revision) { typing.snugBottom }
    val fixEarlierWords = remember(revision) { typing.fixEarlierWords }
    val localCurrency = remember(revision) { typing.localCurrency }
    var copied by remember(transcript) { mutableStateOf(false) }
    fun open(next: Page) {
        // A send in progress keeps the form; leaving it otherwise drops what was written.
        if (page == Page.Feedback && next != Page.Feedback) { if (Feedback.sending) return; Feedback.close() }
        if (phase != SpeechPhase.Idle) cancel(); page = next
    }
    BackHandler(page != Page.Home) { open(page.parent) }
    // Home's dictation result, painted over in the form's picture of Hex: a transcript never leaves the phone.
    var transcriptCard by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var transcriptCut by remember { mutableStateOf(false) }
    // With Labs › Keyboard › Test keyboard on Home, what was typed there is painted over too.
    var practiceCard by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var practiceCut by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    val cardRadius = with(LocalDensity.current) { 14.dp.toPx() }
    fun sendFeedback() {
        val activity = context as? Activity ?: return
        if (capturing) return
        capturing = true
        // Square when scrolled part out of view, so the cut edge's corners are covered too.
        val hide = listOfNotNull(
            transcriptCard?.takeIf { transcript.isNotEmpty() }?.let { it to transcriptCut },
            practiceCard?.takeIf { testOnHome && practice.isNotEmpty() }?.let { it to practiceCut },
        ).map { (r, cut) -> android.graphics.RectF(r.left, r.top, r.right, r.bottom) to if (cut) 0f else cardRadius }
        Feedback.captureWindow(activity, hide) { picture ->
            capturing = false
            Feedback.start("Home", picture)
            open(Page.Feedback)
        }
    }

    Box(Modifier.fillMaxSize().background(colorResource(R.color.page)).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter) {
        key(page) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (page == Page.Home) Image(painterResource(R.drawable.hex_mark), null, Modifier.size(27.dp),
                            colorFilter = ColorFilter.tint(colorResource(R.color.ink)))
                        else Box(Modifier.size(44.dp).clickable(role = Role.Button) { open(page.parent) },
                            contentAlignment = Alignment.CenterStart) {
                            Image(painterResource(R.drawable.ic_back), stringResource(R.string.back), Modifier.size(24.dp),
                                colorFilter = ColorFilter.tint(colorResource(R.color.ink)))
                        }
                        if (page == Page.Home) Spacer(Modifier.width(10.dp))
                        Label(when {
                            page == Page.Licence -> licence
                            page == Page.Feedback && Feedback.phase is Feedback.Phase.Sent -> stringResource(R.string.feedback_thanks_title)
                            else -> stringResource(page.title)
                        }, size = 26, weight = FontWeight.SemiBold,
                            lines = 2, mod = Modifier.semantics { heading() })
                    }
                    if (page == Page.Home) {
                        val steps = listOf(setup.mic, setup.chosen).count { !it }
                        val status = when {
                            steps > 0 -> pluralStringResource(R.plurals.home_finish_setup, steps, steps)
                            // Setup's download still running after it: the first dictations use the smaller built-in model.
                            model is ModelStore.State.Loading -> stringResource(R.string.home_ready_downloading, model.percent)
                            else -> stringResource(R.string.home_ready)
                        }
                        Row((if (steps > 0) Modifier.clickable(role = Role.Button) { setupPage(1) } else Modifier)
                            .heightIn(min = if (steps > 0) 44.dp else 26.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (steps == 0) Image(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp),
                                colorFilter = ColorFilter.tint(colorResource(R.color.quiet)))
                            Spacer(Modifier.width(4.dp)); Label(status, muted = true, size = 14)
                            if (steps > 0) Label("  ›", muted = true)
                        }
                    }
                }
                when (page) {
                    Page.Home -> {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colorResource(R.color.ink))
                            .height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).fillMaxHeight().clickable(phase != SpeechPhase.Transcribing, role = Role.Button) { dictate() },
                                contentAlignment = Alignment.Center) {
                                Label(stringResource(when (phase) {
                                    SpeechPhase.Idle -> R.string.home_dictate
                                    SpeechPhase.Transcribing -> R.string.home_transcribing
                                    else -> R.string.home_finish
                                }), inverted = true, weight = FontWeight.SemiBold)
                            }
                            if (phase != SpeechPhase.Idle) Box(Modifier.fillMaxHeight().width(68.dp).clickable(role = Role.Button) { cancel() },
                                contentAlignment = Alignment.Center) { Label(stringResource(R.string.home_cancel), inverted = true, size = 14) }
                        }
                        if (transcript.isNotEmpty()) Card(Modifier.onGloballyPositioned {
                            transcriptCard = it.boundsInWindow()
                            transcriptCut = transcriptCard!!.height < it.size.height - 1 || transcriptCard!!.width < it.size.width - 1
                        }) {
                            SelectionContainer { Label(transcript, mod = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp), lines = Int.MAX_VALUE) }
                            // iPhone Hex's Copy and Clear. Android 13 and later show their own copied preview.
                            Row(Modifier.padding(horizontal = 4.dp)) {
                                Action(stringResource(if (copied) R.string.home_copied else R.string.home_copy)) {
                                    context.getSystemService(ClipboardManager::class.java)
                                        ?.setPrimaryClip(hexClip(context.getString(R.string.app_name), transcript))
                                    copied = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                                }
                                Action(stringResource(R.string.home_clear), clear)
                            }
                        }
                        if (notice != null) Label(notice, muted = true, size = 14, lines = 3)
                        if (testOnHome) PracticeCard(practice, Modifier.onGloballyPositioned {
                            practiceCard = it.boundsInWindow()
                            practiceCut = practiceCard!!.height < it.size.height - 1 || practiceCard!!.width < it.size.width - 1
                        }) { practice = it }
                        Updates.HomeCard()
                        Card {
                            listOf(Page.Dictation, Page.Keyboard, Page.Privacy, Page.Labs).forEachIndexed { i, dest ->
                                if (i != 0) Rule()
                                Entry(stringResource(dest.title), action = { open(dest) })
                            }
                        }
                        Card {
                            Entry(stringResource(R.string.home_keyboard_settings), value = "↗", action = systemSettings)
                            Rule(); Entry(stringResource(R.string.home_run_setup), action = { setupPage(1) })
                            if (Feedback.available) { Rule(); Entry(stringResource(R.string.feedback_send_feedback), action = ::sendFeedback) }
                        }
                        Updates.SettingsCard()
                        // This fork's build: where it comes from and which commit, so a report can name it.
                        Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
                            Label(listOf("dgunay/hex", BuildConfig.FORK_BRANCH, BuildConfig.FORK_COMMIT).filter { it.isNotEmpty() }
                                .joinToString(" · "), muted = true, size = 13)
                        }
                    }
                    Page.Dictation -> {
                        Card {
                            Entry(stringResource(R.string.settings_style), value = stringResource(style.label), action = { open(Page.Styles) })
                            Rule(); Toggle(stringResource(R.string.dictation_lowercase), stringResource(R.string.dictation_lowercase_detail),
                                lowercase) { speech.lowercase = it }
                            Rule(); Toggle(stringResource(R.string.dictation_format_lists), stringResource(R.string.dictation_format_lists_detail),
                                formatLists) { speech.formatLists = it }
                            Rule(); Toggle(stringResource(R.string.dictation_spoken_punctuation), stringResource(R.string.dictation_spoken_punctuation_detail),
                                spokenPunctuation) { speech.spokenPunctuation = it }
                            Rule(); Toggle(stringResource(R.string.dictation_end_with_period), stringResource(R.string.dictation_end_with_period_detail),
                                endWithPeriod) { speech.endWithPeriod = it }
                            Rule(); Entry(stringResource(R.string.settings_dictation_language),
                                if (selectedLanguage == null) languageList else null,
                                selectedLanguage?.label ?: stringResource(R.string.settings_automatic), { open(Page.Language) })
                        }
                        Card {
                            // Whisper translates only into English, and Hex offers it only for Spanish: say which pair, and when
                            // the Dictation language means the switch does nothing.
                            Toggle(stringResource(R.string.settings_translate), stringResource(when {
                                !translatable -> R.string.settings_translate_needs_spanish
                                listening -> R.string.settings_translate_heard
                                else -> R.string.settings_translate_detail
                            }), translate, noteLines = 3) { speech.translation = it }
                            Rule(); Toggle(stringResource(R.string.settings_clean),
                                stringResource(if (cleanAvailable) R.string.settings_clean_detail else R.string.settings_clean_unavailable),
                                clean && cleanAvailable, enabled = cleanAvailable) { speech.clean = it }
                            Rule(); Toggle(stringResource(R.string.dictation_vocabulary), stringResource(R.string.dictation_vocabulary_detail),
                                customVocabulary) { speech.customVocabulary = it }
                            if (customVocabulary) {
                                val ink = colorResource(R.color.ink)
                                BasicTextField(value = vocabularyDraft, onValueChange = {
                                    vocabularyDraft = it; speech.vocabularyTerms = it.split('\n'); words.edited()
                                }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp),
                                    textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                                    cursorBrush = SolidColor(ink), decorationBox = { field ->
                                        Box { if (vocabularyDraft.isEmpty()) Label(stringResource(R.string.dictation_vocabulary_hint), muted = true); field() }
                                    })
                            }
                            WordsRows(speech, words, revision, customVocabulary, { open(Page.Replacements) }, { open(Page.WordsFile) })
                        }
                        Card {
                            val action = modelAction(model)
                            Entry(stringResource(R.string.model_title), modelStatus(model), action?.let { stringResource(it) } ?: "",
                                if (action != null) download else null)
                            // Not while Automatic chooses among several languages: those dictations all use today's model.
                            // Chosen for this phone (Labs › Pick the English model for this phone), the line says what is
                            // true now: waiting for Wi-Fi, downloading, stopped, or in use.
                            val size = ModelStore.english.megabytes
                            val line = if (!fastEnglish || listening) null else if (chosenForPhone) when (english) {
                                ModelStore.State.Ready -> stringResource(R.string.fast_english_chosen)
                                ModelStore.State.WaitingForWifi -> stringResource(R.string.fast_english_chosen_waiting, size)
                                is ModelStore.State.Loading -> stringResource(R.string.fast_english_chosen_loading, size, english.percent)
                                is ModelStore.State.Retry -> stringResource(R.string.fast_english_chosen_problem, stringResource(fastEnglishProblem(english.problem)))
                                ModelStore.State.Available -> null
                            } else if (english == ModelStore.State.Ready) stringResource(R.string.fast_english_in_use) else null
                            if (line != null) { Rule(); Entry(line, action = { open(Page.Labs) }, titleLines = 3) }
                        }
                    }
                    Page.Keyboard -> {
                        Card {
                            Entry(stringResource(R.string.settings_keyboard_layout),
                                if (selectedLayout == null) stringResource(R.string.settings_layout_follows, automatic.label) else null,
                                selectedLayout?.label ?: stringResource(R.string.settings_automatic), { open(Page.Layout) })
                            Rule(); Entry(stringResource(R.string.settings_keyboard_height),
                                value = if (customHeight != null) stringResource(R.string.custom_height_percent, customHeight) else stringResource(height.label),
                                action = { open(Page.Height) })
                            Rule(); Toggle(stringResource(R.string.settings_auto_capitalisation), stringResource(R.string.settings_auto_capitalisation_detail),
                                autoCapitalize) { typing.autoCapitalize = it }
                            Rule(); Toggle(stringResource(R.string.settings_autocorrect), stringResource(R.string.settings_autocorrect_detail), autocorrect) { typing.autocorrect = it }
                            // Shown under Autocorrect while it is on, as on iPhone (it was alone on an Experiments page, on by default).
                            if (autocorrect) { Rule(); Toggle(stringResource(R.string.settings_spatial), stringResource(R.string.settings_spatial_detail), spatial) { typing.spatial = it } }
                            if (autocorrect) { Rule(); Toggle(stringResource(R.string.strong_autocorrect), stringResource(R.string.strong_autocorrect_detail), strongAutocorrect) { typing.strongAutocorrect = it } }
                            Rule(); Toggle(stringResource(R.string.fix_earlier_words), stringResource(R.string.fix_earlier_words_detail), fixEarlierWords) { typing.fixEarlierWords = it }
                            Rule(); Toggle(stringResource(R.string.settings_swipe), stringResource(R.string.settings_swipe_detail), swipe) { typing.swipe = it }
                            Rule(); Toggle(stringResource(R.string.settings_swear_words), stringResource(R.string.settings_swear_words_detail), swearWords) { typing.suggestSwearWords = it }
                            // The words the keyboard keeps and suggests are Android's own personal dictionary.
                            Rule(); Entry(stringResource(R.string.settings_personal_dictionary), stringResource(R.string.settings_personal_dictionary_detail), "↗",
                                { try { context.startActivity(Intent(Settings.ACTION_USER_DICTIONARY_SETTINGS)) } catch (_: android.content.ActivityNotFoundException) {} })
                            Rule(); Toggle(stringResource(R.string.settings_popups), stringResource(R.string.settings_popups_detail), popups) { typing.popups = it }
                            Rule(); Toggle(stringResource(R.string.settings_haptics), stringResource(R.string.settings_haptics_detail), haptics) { typing.haptics = it }
                            Rule(); Toggle(stringResource(R.string.snug_bottom), stringResource(R.string.snug_bottom_detail), snugBottom) { typing.snugBottom = it }
                        }
                        // With Labs › Keyboard › Test keyboard on Home, the field is on Home instead.
                        if (!testOnHome) PracticeCard(practice) { practice = it }
                    }
                    Page.Privacy -> {
                        // A statement, not rows that look tappable.
                        // The promise is never cut short: it wraps, with the lock beside its first line.
                        Row(verticalAlignment = Alignment.Top) {
                            Image(painterResource(R.drawable.ic_lock), null, Modifier.padding(top = 3.dp).size(15.dp), colorFilter = ColorFilter.tint(colorResource(R.color.ink)))
                            Spacer(Modifier.width(8.dp)); Label(stringResource(R.string.settings_privacy_line), weight = FontWeight.Medium, lines = Int.MAX_VALUE)
                        }
                        Label(stringResource(R.string.settings_privacy_detail), muted = true, size = 14, lines = Int.MAX_VALUE)
                        // What each lab keeps, one row per lab under its own name: rows with no arrow, so they read as a
                        // list, not as links. The policy, one tap below, keeps the long form.
                        Label(stringResource(R.string.settings_privacy_labs), muted = true, size = 14, lines = Int.MAX_VALUE)
                        Card {
                            listOf(R.string.learn_fixes to R.string.settings_privacy_lab_fixes,
                                R.string.adaptive_touch to R.string.settings_privacy_lab_touch,
                                R.string.fast_taps to R.string.settings_privacy_lab_fast_taps,
                                R.string.pick_model to R.string.settings_privacy_lab_model,
                                R.string.clipboard_history to R.string.settings_privacy_lab_clipboard,
                                R.string.imported_words to R.string.settings_privacy_lab_words,
                                R.string.learn_words to R.string.settings_privacy_lab_learned).forEachIndexed { i, (name, keeps) ->
                                if (i != 0) Rule()
                                Entry(stringResource(name), stringResource(keeps), titleLines = Int.MAX_VALUE, noteLines = Int.MAX_VALUE)
                            }
                        }
                        Label(stringResource(R.string.settings_privacy_speech_requests), muted = true, size = 14, lines = Int.MAX_VALUE)
                        Label(stringResource(R.string.settings_privacy_speech_recognizer), muted = true, size = 14, lines = Int.MAX_VALUE)
                        Label(stringResource(R.string.settings_privacy_feedback), muted = true, size = 14, lines = Int.MAX_VALUE)
                        // Hex Preview's update check; Play builds have none.
                        stringResource(R.string.settings_privacy_updates).takeIf { it.isNotEmpty() }?.let {
                            Label(it, muted = true, size = 14, lines = Int.MAX_VALUE)
                        }
                        Card {
                            Entry(stringResource(R.string.settings_privacy_policy), action = { open(Page.Policy) })
                            Rule(); Entry(stringResource(R.string.settings_licences), action = { open(Page.Licences) })
                        }
                    }
                    Page.Feedback -> FeedbackForm(done = { open(Page.Home) })
                    Page.Diagnostics -> if (BuildConfig.DIAGNOSTICS) DiagnosticsPage()
                    Page.Replacements -> WordReplacementsPage(speech, words, revision)
                    Page.Macros -> MacroListPage(typing, revision)
                    Page.Stickers -> StickersPage()
                    Page.EmailAddresses -> EmailAddressesPage(typing, revision)
                    Page.WordsFile -> WordsFilePage(speech, words, revision)
                    Page.Labs -> CompositionLocalProvider(LocalLabsQuery provides labsQuery.trim()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LabsSearch(labsQuery) { labsQuery = it }
                            LabsHeading(stringResource(R.string.labs_dictation))
                            Card {
                                val size = ModelStore.english.megabytes
                                                // Its line says what the download is and what stays as it was, and is never cut off, however
                                // large the font.
                                Toggle(stringResource(R.string.fast_english), stringResource(R.string.fast_english_detail, size),
                                    fastEnglish, noteLines = Int.MAX_VALUE) {
                                    speech.fastEnglish = it
                                    // Off is the person's choice: Labs › Pick the English model for this phone never turns it
                                    // on again.
                                    speech.fastEnglishOffByHand = ModelChoice.offByHandWhenFasterEnglishTurned(it, speech.fastEnglishOffByHand)
                                    // Off stops a download under way and drops its partial file; a finished one stays
                                    // until Delete download.
                                    if (!it && english != ModelStore.State.Ready) ModelStore.english.delete(context)
                                }
                                if (fastEnglish) {
                                    Rule()
                                    // The download starts on this tap, with its size on the row, or by itself when Labs › Pick the
                                    // English model for this phone chose it. Like the first model's, it waits for Wi-Fi on a
                                    // network that charges for data, unless the person taps Use mobile data.
                                    when (english) {
                                        ModelStore.State.Available -> Entry(stringResource(R.string.fast_english_download, size), value = "",
                                            action = { ModelStore.english.download(context) })
                                        ModelStore.State.WaitingForWifi -> Entry(stringResource(R.string.fast_english_waiting_wifi, size),
                                            value = stringResource(R.string.model_use_mobile_data), action = { ModelStore.english.useMobileData(context) }, titleLines = 2)
                                        is ModelStore.State.Loading -> Entry(stringResource(R.string.fast_english_loading, size, english.percent))
                                        is ModelStore.State.Retry -> Entry(stringResource(fastEnglishProblem(english.problem)),
                                            value = stringResource(R.string.model_try_again), action = { ModelStore.english.download(context) })
                                        ModelStore.State.Ready -> Entry(stringResource(R.string.fast_english_ready, size),
                                            value = stringResource(R.string.fast_english_delete),
                                            action = {
                                                ModelStore.english.delete(context); speech.fastEnglish = false
                                                speech.fastEnglishOffByHand = ModelChoice.offByHandWhenFasterEnglishTurned(false, speech.fastEnglishOffByHand)
                                            })
                                    }
                                }
                                Rule()
                                // Labs › Pick the English model for this phone: off, nothing is measured or kept, and turning it
                                // off deletes its numbers. A setting or download it already made stays, as an ordinary one.
                                // On is a new request: an earlier by-hand off of faster English dictation no longer holds it.
                                Toggle(stringResource(R.string.pick_model), stringResource(R.string.pick_model_detail, size),
                                    pickModel, noteLines = Int.MAX_VALUE) {
                                    speech.fastEnglishOffByHand = ModelChoice.offByHandWhenLabTurned(it, speech.fastEnglishOffByHand)
                                    speech.pickModel = it
                                    if (!it) ModelChoiceStore(context).clear()
                                }
                                Rule()
                                // Labs › Automatic listens for the language: off, Automatic dictates in one language, as before.
                                Toggle(stringResource(R.string.listen_for_language), stringResource(R.string.listen_for_language_detail),
                                    listenForLanguage, noteLines = Int.MAX_VALUE) { speech.listenForLanguage = it }
                                Rule()
                                // Labs › Learn from my fixes: off, the keyboard tracks nothing, applies nothing and
                                // offers no hints; on, the learned word pairs are listed with a switch each.
                                Toggle(stringResource(R.string.learn_fixes), stringResource(R.string.learn_fixes_detail),
                                    learnFixes, noteLines = Int.MAX_VALUE) {
                                    speech.learnFixes = it
                                    if (!it) forgetting = false
                                }
                                if (learnFixes) {
                                    if (learnedFixes.isEmpty()) {
                                        Rule()
                                        Label(stringResource(R.string.learn_fixes_empty), muted = true, size = 13,
                                            lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                                    } else {
                                        learnedFixes.forEach { fix ->
                                            Rule()
                                            Toggle(fix.heard + " → " + fix.meant,
                                                stringResource(R.string.learn_fixes_count, fix.count),
                                                fix.id !in disabledFixes) { on -> fixStore.disable(fix.id, !on) }
                                        }
                                    }
                                }
                                if (learnFixes || storedFixes) {
                                    Rule()
                                    if (forgetting) {
                                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                            .padding(start = 16.dp, end = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Label(stringResource(R.string.learn_fixes_delete_confirm), size = 14,
                                                lines = 2, mod = Modifier.weight(1f))
                                            Action(stringResource(R.string.learn_fixes_cancel)) { forgetting = false }
                                            Action(stringResource(R.string.learn_fixes_delete_action)) {
                                                fixStore.clear(); AdaptiveTouchStore.clear(context); typing.forgetFastTapsGain()
                                                forgetting = false
                                            }
                                        }
                                    } else {
                                        Entry(stringResource(R.string.learn_fixes_delete), action = { forgetting = true })
                                    }
                                }
                                Rule()
                                Toggle(stringResource(R.string.quick_dictation), stringResource(R.string.quick_dictation_detail),
                                    quickDictation, noteLines = Int.MAX_VALUE) {
                                    QuickDictation.setEnabled(context, it); quickDictation = it
                                }
                                Rule()
                                Toggle(stringResource(R.string.speech_recognizer), stringResource(R.string.speech_recognizer_detail),
                                    speechRecognizer, noteLines = Int.MAX_VALUE) {
                                    SpeechRecognizerLab.setEnabled(context, it); speechRecognizer = it
                                }
                                Rule()
                                // Labs › Always use the phone's microphone: off, a connected Bluetooth headset's is used.
                                Toggle(stringResource(R.string.phone_microphone), stringResource(R.string.phone_microphone_detail),
                                    phoneMicrophone, noteLines = Int.MAX_VALUE) { speech.phoneMicrophone = it; phoneMicrophone = it }
                                Rule()
                                // Labs › Dictation sounds: off, dictation is silent and no sound is loaded.
                                DictationSoundRows(dictationSounds, soundSet, { speech.dictationSounds = it }) { open(Page.Sounds) }
                            }
                            LabsHeading(stringResource(R.string.labs_output))
                            Card {
                                Toggle(stringResource(R.string.signature), stringResource(R.string.signature_detail),
                                    signature) { speech.signature = it }
                                if (signature) {
                                    Rule()
                                    val ink = colorResource(R.color.ink)
                                    val problem = Signature.textProblem(signatureDraft)
                                    // Its line goes with the switch: a search that leaves the switch out leaves it out too.
                                    if (labsShows(stringResource(R.string.signature), stringResource(R.string.signature_detail)))
                                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        BasicTextField(value = signatureDraft, onValueChange = {
                                            signatureDraft = it
                                            // An invalid draft never replaces the saved line.
                                            if (Signature.textProblem(it) == null) speech.signatureText = it.trim()
                                        }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                                            textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                                            cursorBrush = SolidColor(ink), decorationBox = { field ->
                                                Box { if (signatureDraft.isEmpty()) Label(Signature.DEFAULT_TEXT, muted = true); field() }
                                            })
                                        if (problem != null) Label(stringResource(when (problem) {
                                            Signature.Problem.Line -> R.string.signature_one_line
                                            Signature.Problem.Length -> R.string.signature_too_long
                                        }), size = 13, muted = true)
                                    }
                                    Rule()
                                    Toggle(stringResource(R.string.signature_same_line), null,
                                        signatureSameLine) { speech.signatureSameLine = it }
                                }
                            }
                            LabsHeading(stringResource(R.string.labs_keyboard))
                            Card {
                                HardwareKeyboardRows(typing, revision) { open(Page.HardwareShortcuts) }
                                Rule()
                                Toggle(stringResource(R.string.letter_symbols), stringResource(R.string.letter_symbols_detail),
                                    letterSymbols) { typing.letterSymbols = it }
                                Rule()
                                Toggle(stringResource(R.string.shift_recases), stringResource(R.string.shift_recases_detail),
                                    shiftRecases, noteLines = Int.MAX_VALUE) { typing.shiftRecases = it }
                                Toggle(stringResource(R.string.number_row), stringResource(R.string.number_row_detail),
                                    numberRow) { typing.numberRow = it }
                                Rule()
                                Toggle(stringResource(R.string.local_currency), stringResource(R.string.local_currency_detail),
                                    localCurrency) { typing.localCurrency = it }
                                Rule()
                                Toggle(stringResource(R.string.emoji_suggestions), stringResource(R.string.emoji_suggestions_detail),
                                    emojiSuggestions) { typing.emojiSuggestions = it }
                                Rule()
                                // Labs › Keyboard › Emoji search: off, the emoji panel has no search bar.
                                Toggle(stringResource(R.string.emoji_search), stringResource(R.string.emoji_search_detail),
                                    emojiSearch) { typing.emojiSearch = it }
                                Rule()
                                Toggle(stringResource(R.string.emoji_shortcodes), stringResource(R.string.emoji_shortcodes_detail),
                                    emojiShortcodes) { typing.emojiShortcodes = it }
                                // Labs › Keyboard › Emoji favourites: off, the panel is the picker's alone and no pins are read.
                                Toggle(stringResource(R.string.emoji_favourites), stringResource(R.string.emoji_favourites_detail),
                                    emojiFavourites, noteLines = Int.MAX_VALUE) { typing.emojiFavourites = it }
                                Rule()
                                Toggle(stringResource(R.string.typing_log), stringResource(R.string.typing_log_detail),
                                    typingLog, noteLines = Int.MAX_VALUE) { typing.typingLog = it }
                                if (typingLog || typingLogBytes > 0) {
                                    Rule()
                                    Entry(stringResource(R.string.typing_log_delete),
                                        note = android.text.format.Formatter.formatShortFileSize(context, typingLogBytes),
                                        action = { TypingLog.clear { typingLogBytes = 0 } })
                                }
                                Rule()
                                Toggle(stringResource(R.string.keyboard_tools), stringResource(R.string.keyboard_tools_detail),
                                    keyboardTools) { typing.keyboardTools = it }
                                Rule()
                                // Labs › Keyboard › Keyboard tools between words: needs Keyboard tools; off, the strip is as before.
                                Toggle(stringResource(R.string.tools_between_words), stringResource(R.string.tools_between_words_detail),
                                    toolsBetweenWords, noteLines = Int.MAX_VALUE) { typing.toolsBetweenWords = it }
                                Rule()
                                Toggle(stringResource(R.string.smart_quotes), stringResource(R.string.smart_quotes_detail),
                                    smartQuotes) { typing.smartQuotes = it }
                                Rule()
                                Toggle(stringResource(R.string.swipe_delete_letters), stringResource(R.string.swipe_delete_letters_detail),
                                    swipeDeleteLetters) { typing.swipeDeleteLetters = it }
                                Rule()
                                DeleteWordsRows(typing, revision)
                                Rule()
                                // Labs › Keyboard › Keyboard width: Full is the whole width, as always, so it is the lab off.
                                Entry(stringResource(R.string.keyboard_width), stringResource(R.string.keyboard_width_detail),
                                    value = stringResource(keyboardWidth.label), action = { open(Page.Widths) })
                                Rule()
                                // Labs › Keyboard › Middle gap: Off is the keys side by side, as always, so it is the lab off.
                                Entry(stringResource(R.string.key_gap), stringResource(R.string.key_gap_detail),
                                    value = stringResource(keyGap.label), action = { open(Page.Gaps) })
                                Rule()
                                // Labs › Keyboard › Hex button beside the keys: off, the space beside the keys stays empty.
                                Toggle(stringResource(R.string.hex_beside), stringResource(R.string.hex_beside_detail),
                                    hexBeside) { typing.hexBeside = it; hexBeside = it }
                                Rule()
                                // Labs › Keyboard › Voice bars across the keyboard: off, the keys stay while Hex records.
                                Toggle(stringResource(R.string.voice_bars), stringResource(R.string.voice_bars_detail),
                                    voiceBars) { typing.voiceBars = it; voiceBars = it }
                                Rule()
                                // Labs › Keyboard › Slide to cancel: off, a held Hex key shows ✓ and only ✕ discards.
                                Toggle(stringResource(R.string.slide_cancel), stringResource(R.string.slide_cancel_detail),
                                    slideCancel, noteLines = Int.MAX_VALUE) { typing.slideCancel = it; slideCancel = it }
                                Rule()
                                // Labs › Keyboard › Typing heat: off, nothing burns behind the keys. Its fire is drawn by Android 13's shaders.
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                    Toggle(stringResource(R.string.typing_heat), stringResource(R.string.typing_heat_detail),
                                        typingHeat, noteLines = Int.MAX_VALUE) { typing.typingHeat = it; typingHeat = it }
                                    Rule()
                                }
                                // Labs › Keyboard › Number pad for card codes: off, such a field opens on the letters.
                                Toggle(stringResource(R.string.card_code_pad), stringResource(R.string.card_code_pad_detail),
                                    cardCodePad) { typing.cardCodePad = it; cardCodePad = it }
                                Rule()
                                // Labs › Keyboard › Hold ?123 for the number pad: off, ?123 held is ?123 tapped.
                                Toggle(stringResource(R.string.hold_number_pad), stringResource(R.string.hold_number_pad_detail),
                                    holdNumberPad) { typing.holdNumberPad = it; holdNumberPad = it }
                                Rule()
                                // Labs › Keyboard › Words fix themselves as you type: off, a word changes at space, as always.
                                Toggle(stringResource(R.string.live_words), stringResource(R.string.live_words_detail),
                                    liveWords, noteLines = Int.MAX_VALUE) { typing.liveWords = it; liveWords = it }
                                Rule()
                                // Labs › Keyboard › Number row slips: off, a number-row digit ends the word as always.
                                Toggle(stringResource(R.string.digit_slips), stringResource(R.string.digit_slips_detail),
                                    digitSlips) { typing.digitSlips = it; digitSlips = it }
                                Rule()
                                // Labs › Keyboard › Hold delay: Default is today's timing, so it is the lab off.
                                Entry(stringResource(R.string.hold_delay), stringResource(R.string.hold_delay_detail),
                                    value = if (holdDelay == HoldDelay.Custom) stringResource(R.string.hold_delay_millis, typing.holdKeysMillis)
                                        else stringResource(holdDelay.label), action = { open(Page.HoldDelays) })
                                Rule()
                                // Labs › Keyboard › Hold space: Change language is what a hold has always done, so it is the lab off.
                                Entry(stringResource(R.string.hold_space), stringResource(R.string.hold_space_detail),
                                    value = stringResource(holdSpace.label), action = { open(Page.Holds) })
                                Rule()
                                ImportedWordsRows(typing, revision)
                                Rule()
                                Toggle(stringResource(R.string.marks_take_fix_space), stringResource(R.string.marks_take_fix_space_detail),
                                    marksTakeFixSpace) { typing.marksTakeFixSpace = it }
                                Rule()
                                Toggle(stringResource(R.string.marks_keep_space), stringResource(R.string.marks_keep_space_detail),
                                    marksKeepSpace) { typing.marksKeepSpace = it }
                                Rule()
                                Toggle(stringResource(R.string.word_mark_space), stringResource(R.string.word_mark_space_detail),
                                    wordMarkSpace) { typing.wordMarkSpace = it }
                                Rule()
                                Toggle(stringResource(R.string.hold_click), stringResource(R.string.hold_click_detail),
                                    holdClick) { typing.holdClick = it }
                                Rule()
                                Toggle(stringResource(R.string.slide_ticks), stringResource(R.string.slide_ticks_detail),
                                    slideTicks) { typing.slideTicks = it }
                                Rule()
                                Toggle(stringResource(R.string.closing_quote_takes_space), stringResource(R.string.closing_quote_takes_space_detail),
                                    closingQuoteTakesSpace) { typing.closingQuoteTakesSpace = it }
                                Rule()
                                Toggle(stringResource(R.string.more_suggestions), stringResource(R.string.more_suggestions_detail),
                                    moreSuggestions) { typing.moreSuggestions = it }
                                Rule()
                                Toggle(stringResource(R.string.swiftkey_layout), stringResource(R.string.swiftkey_layout_detail),
                                    swiftKeyLayout) { typing.swiftKeyLayout = it }
                                Rule()
                                Toggle(stringResource(R.string.compact_german), stringResource(R.string.compact_german_detail),
                                    compactGerman) { typing.compactGerman = it }
                                Rule()
                                // Labs › Keyboard › Pinyin: off, the keys type only the layout's letters.
                                Toggle(stringResource(R.string.pinyin), stringResource(R.string.pinyin_detail), pinyin,
                                    noteLines = Int.MAX_VALUE) { typing.pinyin = it }
                                if (pinyin) {
                                    Rule()
                                    PinyinScript(pinyinTraditional) { typing.pinyinTraditional = it }
                                }
                                Toggle(stringResource(R.string.hungarian_qwerty), stringResource(R.string.hungarian_qwerty_detail),
                                    hungarianQwerty) { typing.hungarianQwerty = it }
                                // Labs › Keyboard › Arabic layout: off, العربية is not listed in Keyboard › Keyboard layout,
                                // and a layout chosen before is kept until the lab is on again.
                                Toggle(stringResource(R.string.arabic_layout), stringResource(R.string.arabic_layout_detail),
                                    arabicLayout, noteLines = Int.MAX_VALUE) { typing.arabicLayout = it }
                                Rule()
                                // Labs › Keyboard › Korean layout (#4252): off, 한국어 is not listed in Keyboard › Keyboard
                                // layout, and a layout chosen before is kept until the lab is on again.
                                Toggle(stringResource(R.string.korean_layout), stringResource(R.string.korean_layout_detail),
                                    koreanLayout, noteLines = Int.MAX_VALUE) { typing.koreanLayout = it }
                                Rule()
                                Toggle(stringResource(R.string.learn_words), stringResource(R.string.learn_words_detail),
                                    learnWords) { typing.learnWords = it }
                                Rule()
                                // Labs › Keyboard › Looser fast taps: off, every tap is read with the same spread, nothing is tuned,
                                // and what it tuned is forgotten.
                                Toggle(stringResource(R.string.fast_taps), stringResource(R.string.fast_taps_detail),
                                    fastTaps, noteLines = Int.MAX_VALUE) { typing.fastTaps = it; if (!it) typing.forgetFastTapsGain() }
                                Rule()
                                Toggle(stringResource(R.string.letter_spaces), stringResource(R.string.letter_spaces_detail),
                                    letterSpaces) { typing.letterSpaces = it }
                                Rule()
                                Toggle(stringResource(R.string.shifted_words), stringResource(R.string.shifted_words_detail),
                                    shiftedWords) { typing.shiftedWords = it }
                                Rule()
                                // Labs › Keyboard › Adaptive touch: off, the keys read the drawn centres and learn nothing;
                                // what was learned stays on the phone until Reset touch learning or Delete what Hex learned.
                                Toggle(stringResource(R.string.adaptive_touch), stringResource(R.string.adaptive_touch_detail),
                                    adaptiveTouch, noteLines = Int.MAX_VALUE) { typing.adaptiveTouch = it }
                                touchStatus?.let { (taps, active) ->
                                    Label(if (active) stringResource(R.string.adaptive_touch_active) else stringResource(
                                        R.string.adaptive_touch_learning, minOf(taps, AdaptiveTouchModel.ACTIVE_TAPS), AdaptiveTouchModel.ACTIVE_TAPS),
                                        muted = true, size = 13, mod = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
                                }
                                if (adaptiveTouch || touchStored) {
                                    Rule()
                                    if (resettingTouch) {
                                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Label(stringResource(R.string.adaptive_touch_reset_confirm), size = 14, lines = 2,
                                                mod = Modifier.weight(1f))
                                            Action(stringResource(R.string.learn_fixes_cancel)) { resettingTouch = false }
                                            Action(stringResource(R.string.adaptive_touch_reset_action)) {
                                                AdaptiveTouchStore.clear(context); resettingTouch = false
                                            }
                                        }
                                    } else {
                                        Entry(stringResource(R.string.adaptive_touch_reset), action = { resettingTouch = true })
                                    }
                                }
                                Rule()
                                NeuralRows(neuralOn, neural, neuralTiming, neuralTest, neuralTesting,
                                    model = neuralModel, models = remember(neuralOn) { NeuralModels.names(context) },
                                    choose = { typing.neuralModel = it; neuralModel = it; neuralTest = null },
                                    toggle = {
                                        typing.neuralAutocorrect = it
                                        // Off stops a download under way; a finished one stays until Delete download.
                                        if (!it && neural != ModelStore.State.Ready) ModelStore.neural.delete(context)
                                    },
                                    runTest = {
                                        neuralTesting = true
                                        Thread({
                                            val result = NeuralAutocorrect.speedTest(context)
                                            Handler(Looper.getMainLooper()).post { neuralTest = result; neuralTesting = false }
                                        }, "Hex neural speed test").start()
                                    })
                                // Labs › Keyboard › Clipboard history: off deletes every kept text at once, as its line says.
                                Toggle(stringResource(R.string.clipboard_history), stringResource(R.string.clipboard_history_detail),
                                    clipboardHistory, noteLines = Int.MAX_VALUE) {
                                    typing.clipboardHistory = it
                                    if (it) ClipboardHistory.begin(context) else ClipboardHistory.deleteAll(context)
                                }
                                Rule()
                                // Labs › Keyboard › Offer what I just copied: reads only what Clipboard history keeps.
                                Toggle(stringResource(R.string.offer_copied), stringResource(R.string.offer_copied_detail),
                                    offerCopied, noteLines = Int.MAX_VALUE) { typing.offerCopied = it }
                                Rule()
                                // Labs › Keyboard › Clipboard keys: off, the strip is as before; it never turns Clipboard history on.
                                Toggle(stringResource(R.string.clipboard_keys), stringResource(R.string.clipboard_keys_detail),
                                    clipboardKeys, noteLines = Int.MAX_VALUE) { typing.clipboardKeys = it }
                                Rule()
                                // Labs › Keyboard › Macros: off keeps the list, so turning it on again brings it back.
                                Toggle(stringResource(R.string.macros), stringResource(R.string.macros_detail),
                                    macros, noteLines = Int.MAX_VALUE) { typing.macros = it }
                                if (macros) {
                                    Rule()
                                    Entry(stringResource(R.string.macros_list), value = macroCount.toString(),
                                        action = { open(Page.Macros) })
                                }
                                Rule()
                                // Labs › Keyboard › Stickers: off keeps them, and takes Hex out of the share sheet.
                                Toggle(stringResource(R.string.stickers), stringResource(R.string.stickers_detail),
                                    stickers, noteLines = Int.MAX_VALUE) {
                                    typing.stickers = it; ly.anoma.hex.stickers.StickerSharing.setEnabled(context, it)
                                }
                                if (stickers) {
                                    Rule()
                                    Entry(stringResource(R.string.stickers_list), action = { open(Page.Stickers) })
                                    Rule()
                                    Toggle(stringResource(R.string.stickers_from_copies), stringResource(R.string.stickers_from_copies_detail),
                                        stickersFromCopies, noteLines = Int.MAX_VALUE) { typing.stickersFromCopies = it }
                                }
                                Rule()
                                // Labs › Keyboard › Your email addresses: off keeps the list, as Macros does.
                                Toggle(stringResource(R.string.email_suggestions), stringResource(R.string.email_suggestions_detail),
                                    emailSuggestions, noteLines = Int.MAX_VALUE) { typing.emailSuggestions = it }
                                if (emailSuggestions) {
                                    Rule()
                                    Entry(stringResource(R.string.email_addresses_list), value = emailCount.toString(),
                                        action = { open(Page.EmailAddresses) })
                                }
                                Rule()
                                Toggle(stringResource(R.string.password_manager_suggestions),
                                    stringResource(R.string.password_manager_suggestions_detail),
                                    passwordManager) { typing.passwordManagerSuggestions = it }
                                Rule()
                                Toggle(stringResource(R.string.voice_only_mode), stringResource(R.string.voice_only_detail),
                                    voiceOnly, noteLines = Int.MAX_VALUE) {
                                    typing.voiceOnly = it; VoiceOnly.setEnabledFromSettings(context, it)
                                }
                                Rule()
                                Toggle(stringResource(R.string.speech_requests), stringResource(R.string.speech_requests_detail),
                                    speechRequests, noteLines = Int.MAX_VALUE) {
                                    SpeechRequests.setEnabled(context, it); speechRequests = it
                                }
                                Rule()
                                // Labs › Keyboard › Voice bar from the Hex menu: off, the Hex menu has no Voice only.
                                Toggle(stringResource(R.string.voice_bar_from_menu), stringResource(R.string.voice_bar_from_menu_detail),
                                    voiceBarFromMenu) { typing.voiceBarFromMenu = it }
                                Rule()
                                // Labs › Keyboard › Open as the voice bar: needs Voice bar from the Hex menu; off, the keys show as before.
                                Toggle(stringResource(R.string.voice_bar_first), stringResource(R.string.voice_bar_first_detail),
                                    voiceBarFirst, noteLines = Int.MAX_VALUE) { typing.voiceBarFirst = it }
                                Rule()
                                // Labs › Keyboard › Hex key on the left: off, the Hex key stays at the strip's right end.
                                Toggle(stringResource(R.string.hex_key_left), stringResource(R.string.hex_key_left_detail),
                                    hexKeyLeft) { typing.hexKeyLeft = it }
                                Rule()
                                // Labs › Keyboard › Show when Hex isn't learning: off, the strip shows no mark in a private field.
                                Toggle(stringResource(R.string.private_field_icon), stringResource(R.string.private_field_icon_detail),
                                    privateFieldIcon) { typing.privateFieldIcon = it }
                                Rule()
                                // Labs › Keyboard › Volume in the Hex menu: off, the Hex menu has no Volume row.
                                Toggle(stringResource(R.string.volume_in_menu), stringResource(R.string.volume_in_menu_detail),
                                    volumeInMenu) { typing.volumeInMenu = it }
                                Rule()
                                // Labs › Keyboard › Recent languages first: off, the Language page keeps its fixed order.
                                Toggle(stringResource(R.string.recent_languages_first),
                                    stringResource(R.string.recent_languages_first_detail),
                                    recentLanguagesFirst) { typing.recentLanguagesFirst = it }
                                Rule()
                                // Labs › Keyboard › Key click volume: off, the keys click at the phone's own level.
                                KeyClickRows(typing, revision)
                                Rule()
                                // Labs › Keyboard › Keypress vibration strength: off, typing taps are the phone's usual tap.
                                KeyVibrationRows(typing, revision)
                                Rule()
                                // Labs › Keyboard › Custom height: off, the keys are Settings › Keyboard › Height's step.
                                CustomHeightRows(typing, revision)
                                Rule()
                                // Labs › Keyboard › Key colors: iPhone Hex's key themes, the keys only. Off, the keys are
                                // Automatic's whatever Color says; the choice is kept for the next time it is on.
                                Toggle(stringResource(R.string.key_colors), null, keyColors) { typing.keyColors = it }
                                if (keyColors) {
                                    Rule()
                                    Entry(stringResource(R.string.key_color), value = stringResource(keyColor.label),
                                        action = { open(Page.KeyColors) })
                                }
                                Rule()
                                Toggle(stringResource(R.string.test_keyboard_on_home), stringResource(R.string.test_keyboard_on_home_detail),
                                    testOnHome) { typing.testKeyboardOnHome = it }
                            }
                            // Hex Preview and debug builds only.
                            if (BuildConfig.DIAGNOSTICS) {
                                LabsHeading(stringResource(R.string.labs_troubleshooting))
                                Card {
                                    Entry(stringResource(R.string.diagnostics), stringResource(R.string.diagnostics_detail),
                                        action = { open(Page.Diagnostics) })
                                }
                            }
                        }
                    }
                    // Gboard's list of heights, Normal in the middle; the keyboard changes the next time it opens. With Labs ›
                    // Keyboard › Custom height on, a step moves its slider there, and the step at its percent is ticked.
                    Page.Height -> Card {
                        KeyboardHeight.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            val ticked = if (customHeight != null) it.percent == customHeight else it == height
                            Entry(stringResource(it.label), value = if (ticked) "✓" else "", action = {
                                typing.height = it
                                if (customHeight != null) typing.customHeightPercent = it.percent
                                open(Page.Keyboard)
                            })
                        }
                    }
                    Page.KeyColors -> Card {
                        KeyColor.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), value = if (it == keyColor) "✓" else "", action = { typing.keyColor = it; open(Page.Labs) })
                        }
                    }
                    Page.HoldDelays -> HoldDelayPage(typing, revision, holdDelay) { open(Page.Labs) }
                    Page.Gaps -> Card {
                        KeyGap.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), if (it == KeyGap.Off) null else stringResource(R.string.key_gap_dp, it.dp.toInt()),
                                value = if (it == keyGap) "✓" else "", action = { typing.keyGap = it; open(Page.Labs) })
                        }
                    }
                    Page.Widths -> Card {
                        KeyboardWidth.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), if (it == KeyboardWidth.Full) null else stringResource(R.string.keyboard_width_dp, it.dp.toInt()),
                                value = if (it == keyboardWidth) "✓" else "", action = { typing.keyboardWidth = it; open(Page.Labs) })
                        }
                    }
                    Page.Holds -> Card {
                        HoldSpace.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), stringResource(it.detail),
                                value = if (it == holdSpace) "✓" else "", action = { typing.holdSpace = it; open(Page.Labs) })
                        }
                    }
                    Page.Sounds -> SoundSetPage(soundSet) { speech.soundSet = it }
                    Page.HardwareShortcuts -> HardwareShortcutPage(typing, revision) { open(Page.Labs) }
                    Page.Styles -> Card {
                        Style.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), value = if (it == style) "✓" else "", action = { speech.style = it; open(Page.Dictation) })
                        }
                    }
                    Page.Language, Page.Layout -> Card {
                        val layout = page == Page.Layout
                        // Layouts and dictation languages are separate lists that happen to match today.
                        val choices: List<Triple<String?, Boolean, () -> Unit>> =
                            if (layout) (listOf(null) + Spoken.available(arabicLayout, koreanLayout)).map { Triple(it?.label, it == selectedLayout, { typing.layout = it }) }
                            else (listOf(null) + DictationLanguage.entries).map { Triple(it?.label, it == selectedLanguage, { speech.language = it }) }
                        choices.forEachIndexed { i, (label, chosen, pick) ->
                            if (i != 0) Rule()
                            // Automatic dictates in one language it picks, never the one spoken: its entry says which, now.
                            // With Labs › Automatic listens for the language, it lists the ones it chooses among.
                            Entry(label ?: stringResource(R.string.settings_automatic),
                                if (label != null) null else if (layout) stringResource(R.string.settings_layout_automatic_detail)
                                else if (automaticChoices.size > 1) languageList
                                else languageList + " · " + stringResource(R.string.dictation_language_automatic_detail),
                                if (chosen) "✓" else "", { pick(); open(page.parent) })
                        }
                    }
                    Page.Policy, Page.Licences, Page.Licence -> {
                        val asset = when (page) { Page.Policy -> "privacy-policy.txt"; Page.Licences -> "licenses/credits.txt"; else -> "licenses/$licence" }
                        val text = remember(asset) { context.assets.open(asset).bufferedReader().use { it.readText() } }
                        SelectionContainer { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { Document(text) } }
                        // The credits name these files; each opens here.
                        if (page == Page.Licences) Card {
                            licenceFiles(context).forEachIndexed { i, file ->
                                if (i != 0) Rule()
                                Entry(file, action = { licence = file; open(Page.Licence) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun Label(text: String, size: Int = 16, weight: FontWeight = FontWeight.Normal,
                              muted: Boolean = false, inverted: Boolean = false, lines: Int = 1, mod: Modifier = Modifier) {
    BasicText(text, mod, style = TextStyle(fontFamily = inter, fontWeight = weight, fontSize = size.sp,
        lineHeight = (size + 5).sp, color = colorResource(if (inverted) R.color.page else if (muted) R.color.quiet else R.color.ink)),
        maxLines = lines, overflow = TextOverflow.Ellipsis)
}
/** Plain text as paragraphs: hard-wrapped lines joined so they wrap to the screen, and a short first line
 * with no closing punctuation (the policy's section names) set as a heading. */
@Composable private fun Document(text: String) {
    for (block in text.trim().split(Regex("\\n\\s*\\n"))) {
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) continue
        val titled = lines.size > 1 && lines[0].length <= 40 && lines[0].last() !in ".,:;!?)"
        if (titled) Column { Label(lines[0], size = 15, weight = FontWeight.SemiBold); Label(reflow(lines.drop(1)), size = 14, lines = Int.MAX_VALUE) }
        else Label(reflow(lines), size = 14, lines = Int.MAX_VALUE)
    }
}
/** Joins a line to the next unless it ends a sentence or a list entry, or ends with an address. */
private fun reflow(lines: List<String>) = buildString {
    for ((i, line) in lines.withIndex()) {
        append(line)
        if (i == lines.lastIndex) break
        val ends = line.last() in ".:;!?)" || line.substringAfterLast(' ').startsWith("http")
        append(if (ends) "\n" else " ")
    }
}
@Composable internal fun Action(text: String, onClick: () -> Unit) {
    if (!labsShows(text)) return
    Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center) { Label(text, weight = FontWeight.Medium, size = 15) }
}
/** Labs' search ([LabsSearch]): the words typed in its field, trimmed, on the Labs page; empty everywhere else. */
internal val LocalLabsQuery = compositionLocalOf { "" }
/** Whether a settings row titled [title] with [note] under it shows: always, unless Labs is being searched and some
 * word of the search is in neither, whatever its case. */
@Composable internal fun labsShows(title: String, note: String? = null): Boolean {
    val query = LocalLabsQuery.current
    return query.isEmpty() || LabsSearch.matches(query, title, note)
}
internal object LabsSearch {
    fun matches(query: String, vararg text: String?): Boolean {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val haystack = text.filterNotNull().joinToString(" ").lowercase()
        return words.all { it in haystack }
    }
}
/** A Labs section's heading (Dictation, Output, Keyboard…), which a search leaves out: its matches stand on their own. */
@Composable private fun LabsHeading(text: String) {
    if (LocalLabsQuery.current.isNotEmpty()) return
    Label(text, muted = true, size = 14, mod = Modifier.padding(start = 16.dp))
}
/** The field at the top of Labs: typing in it leaves only the labs whose name or description holds every word. */
@Composable private fun LabsSearch(query: String, change: (String) -> Unit) {
    val ink = colorResource(R.color.ink)
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(value = query, onValueChange = change, singleLine = true,
                modifier = Modifier.weight(1f).padding(16.dp),
                textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                cursorBrush = SolidColor(ink), decorationBox = { field ->
                    Box { if (query.isEmpty()) Label(stringResource(R.string.labs_search), muted = true); field() }
                })
            if (query.isNotEmpty()) CompositionLocalProvider(LocalLabsQuery provides "") {
                Action(stringResource(R.string.labs_search_clear)) { change("") }
            }
        }
    }
}
@Composable internal fun Card(mod: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(mod.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colorResource(R.color.sheet)), content = content)
}
@Composable internal fun Rule() {
    // Searching Labs: the rows that match stand alone, so the rules between rows go.
    if (LocalLabsQuery.current.isNotEmpty()) return
    Spacer(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(colorResource(R.color.rule)))
}
@Composable private fun RowScope.RowTitle(title: String, note: String?, noteLines: Int = 2, titleLines: Int = 1) {
    Column(Modifier.weight(1f)) {
        Label(title, weight = FontWeight.Medium, lines = titleLines)
        if (note != null) Label(note, size = 13, muted = true, lines = noteLines)
    }
}
@Composable internal fun Entry(title: String, note: String? = null, value: String = "›", action: (() -> Unit)? = null,
                               titleLines: Int = 1, noteLines: Int = 2) {
    if (!labsShows(title, note)) return
    val click = if (action != null) Modifier.clickable(role = Role.Button, onClick = action) else Modifier
    Row(Modifier.fillMaxWidth().then(click).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RowTitle(title, note, noteLines, titleLines)
        if (action != null && value.isNotEmpty()) Label(value, muted = true, size = if (value == "›") 22 else 15)
    }
}
/** A slider in a settings card over [range] in steps of [step], its value shown as [label] puts it, calling [change]
 * as it moves. Hex's own colours, Material's slider for touch and TalkBack. [indented] sets it under the switch above
 * it as one of that switch's own settings (no rule between them); [last] gives the group its bottom space back. */
@Composable internal fun SettingSlider(title: String, value: Int, range: IntRange, step: Int = 10, indented: Boolean = false,
                                       last: Boolean = false, label: (Int) -> String = { "$it%" }, finished: (() -> Unit)? = null,
                                       change: (Int) -> Unit) {
    if (!labsShows(title)) return
    var shown by remember(value) { mutableIntStateOf(value) }
    Column(Modifier.fillMaxWidth().padding(start = if (indented) 40.dp else 16.dp, end = 16.dp,
        top = if (indented) 0.dp else 10.dp, bottom = if (indented && last) 10.dp else 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Label(title, weight = if (indented) FontWeight.Normal else FontWeight.Medium) }
            Label(label(shown), muted = true, size = 15)
        }
        androidx.compose.material3.Slider(value = shown.toFloat(), valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / step - 1,
            onValueChange = { shown = it.roundToInt(); change(shown) }, onValueChangeFinished = finished,
            colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = colorResource(R.color.ink),
                activeTrackColor = colorResource(R.color.ink), inactiveTrackColor = colorResource(R.color.modifier),
                activeTickColor = colorResource(R.color.modifier), inactiveTickColor = colorResource(R.color.ink)))
    }
}
@Composable internal fun Toggle(title: String, note: String?, on: Boolean, enabled: Boolean = true, noteLines: Int = 2,
                                change: (Boolean) -> Unit) {
    if (!labsShows(title, note)) return
    Row(Modifier.fillMaxWidth().toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = change)
        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RowTitle(title, note, noteLines)
        Box(Modifier.size(38.dp, 23.dp).background(colorResource(if (on) R.color.ink else R.color.modifier), RoundedCornerShape(50))
            .padding(3.dp), contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Spacer(Modifier.size(17.dp).background(colorResource(if (on) R.color.page else R.color.key), RoundedCornerShape(50)))
        }
    }
}

/** Labs › Keyboard › Pinyin › Characters: Simplified or Traditional. */
@Composable private fun PinyinScript(traditional: Boolean, choose: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val name = { t: Boolean -> if (t) R.string.pinyin_traditional else R.string.pinyin_simplified }
    Box {
        Entry(stringResource(R.string.pinyin_characters), value = stringResource(name(traditional)) + " ▾", action = { open = true })
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(false, true).forEach { t ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Label(stringResource(name(t)), weight = if (t == traditional) FontWeight.Medium else FontWeight.Normal) },
                    onClick = { open = false; choose(t) })
            }
        }
    }
}

/** The Test keyboard… field: Keyboard's practice field, or Home's with Labs › Keyboard › Test keyboard on Home. */
@Composable
private fun PracticeCard(practice: String, mod: Modifier = Modifier, change: (String) -> Unit) {
    val ink = colorResource(R.color.ink)
    Card(mod) {
        BasicTextField(value = practice, onValueChange = change, maxLines = 4,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
            cursorBrush = SolidColor(ink), decorationBox = { field ->
                Box { if (practice.isEmpty()) Label(stringResource(R.string.settings_test_keyboard), muted = true); field() }
            })
    }
}

/** Labs › Keyboard › Neural autocorrect: the switch, its download as Faster English dictation's, how long space has waited
 * for the model, and a speed test. */
@Composable private fun NeuralRows(on: Boolean, state: ModelStore.State, timing: NeuralAutocorrect.Timing, test: List<Long>?,
                                   testing: Boolean, model: String, models: List<String>, choose: (String) -> Unit,
                                   toggle: (Boolean) -> Unit, runTest: () -> Unit) {
    val context = LocalContext.current
    val size = ModelStore.neural.megabytes
    Toggle(stringResource(R.string.neural_autocorrect), stringResource(R.string.neural_autocorrect_detail, size), on,
        noteLines = Int.MAX_VALUE, change = toggle)
    if (!on) return
    Rule()
    // Models copied onto the phone ([NeuralModels]), to choose instead of the download: shown only when there are some.
    if (models.isNotEmpty()) {
        var open by remember { mutableStateOf(false) }
        val downloaded = stringResource(R.string.neural_model_downloaded)
        Box {
            Entry(stringResource(R.string.neural_model), value = model.ifEmpty { downloaded } + " ▾", action = { open = true })
            androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                (listOf("") + models).forEach { name ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Label(name.ifEmpty { downloaded }, weight = if (name == model) FontWeight.Medium else FontWeight.Normal) },
                        onClick = { open = false; choose(name) })
                }
            }
        }
        Rule()
    }
    when (state) {
        ModelStore.State.Available, ModelStore.State.WaitingForWifi -> Entry(stringResource(R.string.fast_english_download, size), value = "",
            action = { ModelStore.neural.download(context) })
        is ModelStore.State.Loading -> Entry(stringResource(R.string.fast_english_loading, size, state.percent))
        is ModelStore.State.Retry -> Entry(stringResource(when (state.problem) {
            ModelStore.Problem.Connection -> R.string.fast_english_no_connection
            ModelStore.Problem.Space -> R.string.fast_english_no_space
            ModelStore.Problem.Server -> R.string.fast_english_stopped
        }), value = stringResource(R.string.model_try_again), action = { ModelStore.neural.download(context) })
        ModelStore.State.Ready -> {
            Entry(stringResource(R.string.fast_english_ready, size), value = stringResource(R.string.fast_english_delete),
                action = { ModelStore.neural.delete(context); toggle(false) })
            Rule()
            Entry(when {
                testing -> stringResource(R.string.neural_testing)
                test != null -> { val sorted = test.sorted()
                    stringResource(R.string.neural_test_result, sorted[sorted.size / 2], sorted.last()) }
                else -> stringResource(R.string.neural_test)
            }, value = if (testing) "" else "›", action = if (testing) null else runTest)
            Label(if (timing.words == 0) stringResource(R.string.neural_timing_none)
                  else stringResource(R.string.neural_timing, timing.words, timing.medianMs, timing.p95Ms, timing.late),
                muted = true, size = 13, mod = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
        }
    }
}
