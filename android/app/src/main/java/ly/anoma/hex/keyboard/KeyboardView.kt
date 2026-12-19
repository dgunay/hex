package ly.anoma.hex.keyboard

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.children
import androidx.core.view.doOnPreDraw
import ly.anoma.hex.R
import ly.anoma.hex.speech.SpeechPhase
import ly.anoma.hex.typing.Suggestion

/** The keyboard's root view: the strip, then the keys or the Hex menu in their place. [compact] is Labs › Keyboard ›
 * Hardware keyboard: the strip alone, the keys left out, while a Bluetooth or USB keyboard is attached. */
internal class KeyboardView(context: Context, private val ime: HexKeyboard, val compact: Boolean = false) : LinearLayout(context), KeyboardSurface {
    /** Labs › Keyboard › Key colors as these keys were built: another choice builds a new view. */
    val paints = KeyPaints(context, ime.feedback.drawnKeyColor)
    private val feedback = LetterFeedback(this, paints)
    /** The rows' height these keys were built at (Settings › Keyboard › Height, or Labs › Keyboard › Custom height,
     * on this screen). */
    private val size = KeySize.of(resources, ime.feedback.heightShare)
    private val strip = StripView(context, ime, this, compact)
    // Typing log › Mark a problem's note, above the strip while it's open.
    private val noteRow = NoteRow(context, discard = { ime.endNote(keep = false) }, keep = { ime.endNote(keep = true) })
    private val keys = KeyPlaneView(context, ime, this, feedback, size)
    // Labs › Keyboard › Pinyin: its line over the strip while pinyin is typed, and ▾'s candidates in the keys' place.
    private val pinyinBar = PinyinBar(context, strip.stripHeight, ::pickPinyin) { expandPinyin(pinyinGrid.visibility != VISIBLE) }
    private val pinyinGrid = PinyinGrid(context, ::pickPinyin)
    private var pinyinShown: PinyinShown? = null
    private val menu: SpeechMenu
    private var phase = SpeechPhase.Idle
    /** Where the key held for More characters was, so TalkBack's focus can go back to it. */
    private var heldAt: IntArray? = null
    /** Labs › Keyboard › Hex button beside the keys: a big Hex key in the space Keyboard width leaves beside the keys, on
     * the Hex key's side, while that space is at least [BESIDE_MIN] dp. It is the strip's Hex key over again. */
    private val besideMark = android.widget.ImageView(context).apply {
        setImageResource(R.drawable.hex_mark); imageTintList = android.content.res.ColorStateList.valueOf(context.getColor(R.color.ink))
    }
    private val besideCheck = android.widget.ImageView(context).apply {
        setImageResource(R.drawable.ic_check); imageTintList = android.content.res.ColorStateList.valueOf(context.getColor(R.color.ink))
        visibility = GONE
    }
    private val beside = FrameLayout(context).apply {
        isFocusable = true; isClickable = true
        contentDescription = context.getString(R.string.keyboard_hex)
        val radius = 16 * resources.displayMetrics.density
        background = android.graphics.drawable.StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = radius; setColor(context.getColor(R.color.pressed)) })
            addState(intArrayOf(), android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = radius; setColor(context.getColor(R.color.modifier)) })
        }
        val mark = (64 * resources.displayMetrics.density).toInt()
        addView(besideMark, FrameLayout.LayoutParams(mark, mark, android.view.Gravity.CENTER))
        addView(besideCheck, FrameLayout.LayoutParams(mark * 2 / 3, mark * 2 / 3, android.view.Gravity.CENTER))
        setOnClickListener { ime.toggleSpeech() }
        setOnTouchListener { v, e -> strip.hexTouch(v, e) }
        visibility = GONE
    }

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        // On edge-to-edge IME windows the system draws its back and switcher buttons and the
        // gesture handle over the bottom of our window: 48 dp, which Android 14 and later report
        // as the caption bar inside systemBars (navigationBars alone is the 24 dp handle). Keys stay
        // above it. Where the window already ends above the navigation bar (Android 12) it is 0.
        setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            if (barLeft != bars.left || barRight != bars.right || paddingBottom != bars.bottom) {
                barLeft = bars.left; barRight = bars.right
                setPadding(bars.left + side, 0, bars.right + side, bars.bottom)
                // Insets can arrive inside the layout pass that sized the window without them (a new view after
                // a rotation): measure again after it, or the window keeps that height and clips the bottom row.
                post { requestLayout() }
            }
            insets
        }
        setBackgroundColor(context.getColor(R.color.keyboard))
        addView(noteRow, LayoutParams(LayoutParams.MATCH_PARENT, noteRow.rowHeight))
        addView(FrameLayout(context).apply {
            addView(strip, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, strip.stripHeight))
            pinyinBar.visibility = GONE
            addView(pinyinBar, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, strip.stripHeight))
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(keys, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        pinyinGrid.visibility = GONE
        addView(pinyinGrid, LayoutParams(LayoutParams.MATCH_PARENT, keys.menuHeight))
        if (compact) keys.visibility = GONE
        menu = SpeechMenu(context, ime, strip::title, ::closeMenu).apply { visibility = GONE }
        addView(menu, LayoutParams(-1, keys.menuHeight))
        status(SpeechPhase.Idle, if (compact) ime.feedback.hardwareShortcut.hint(context)
            else context.getString(R.string.keyboard_hint_hold))
        // Takes no room in the column: onMeasure and onLayout put it beside the keys, in the padding, which is drawn.
        clipToPadding = false
        addView(beside, LayoutParams(0, 0))
    }

    // The system bars' share of each side, and Labs › Keyboard › Keyboard width's space beside the keys on a wide screen.
    private var barLeft = 0
    private var barRight = 0
    private var side = 0
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(widthMeasureSpec) - barLeft - barRight
        val density = resources.displayMetrics.density
        // Labs › Keyboard › Middle gap is added beside the chosen width: half of it comes off each side's space.
        val gap = ime.feedback.keyGap.px(resources.configuration.screenWidthDp, density)
        val next = if (compact) 0 else (ime.feedback.keyboardWidth.side(available, density) - (gap / 2).toInt()).coerceAtLeast(0)
        if (next != side) { side = next; setPadding(barLeft + side, 0, barRight + side, paddingBottom) }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val margin = (BESIDE_MARGIN * density).toInt()
        val shown = !compact && ime.feedback.hexBeside && side >= BESIDE_MIN * density && keys.visibility == VISIBLE
        val wanted = if (shown) VISIBLE else GONE
        if (beside.visibility != wanted) beside.visibility = wanted
        if (shown) beside.measure(MeasureSpec.makeMeasureSpec(minOf(side - 2 * margin, (BESIDE_MAX * density).toInt()), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec((keys.measuredHeight - 2 * margin).coerceAtLeast(0), MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (beside.visibility != VISIBLE) return
        val margin = (BESIDE_MARGIN * resources.displayMetrics.density).toInt()
        val w = beside.measuredWidth
        // Centred in the space beside the keys, on the Hex key's side.
        val left = if (ime.feedback.hexKeyLeft) barLeft + (side - w) / 2 else (r - l) - paddingRight + (side - w) / 2
        beside.layout(left, keys.top + margin, left + w, keys.top + margin + beside.measuredHeight)
    }

    /** Whether these keys are still the size Settings asks for: a new height needs a new view. */
    fun sized(share: Float) = size.share == share
    fun colored(color: KeyColor) = paints.color == color

    override fun showPage(page: KeyboardPage) {
        keys.showPage(page)
        resizeMenu()
        // What TalkBack names the keyboard as it appears, as Gboard's "English (US) (QWERTY)".
        val title = context.getString(R.string.keyboard_pane, page.language.label)
        if (accessibilityPaneTitle != title) accessibilityPaneTitle = title
    }
    override fun shown(slots: List<Suggestion?>, more: List<Suggestion>, keepScroll: Boolean) =
        strip.suggestions(slots, more, keepScroll)
    override fun undoDictation(shown: Boolean) = strip.undo(shown)
    override fun pinyin(shown: PinyinShown?) {
        pinyinShown = shown
        if (shown == null) { pinyinBar.visibility = GONE; expandPinyin(false); return }
        pinyinBar.show(shown); pinyinBar.visibility = VISIBLE
        if (pinyinGrid.visibility == VISIBLE) { if (shown.spelled.isEmpty()) expandPinyin(false) else pinyinGrid.show(shown.candidates) }
    }
    private fun pickPinyin(index: Int) {
        tap(context, ime.feedback.haptics, Tap.Press)
        expandPinyin(false); ime.engine.pickPinyin(index)
    }
    /** ▾: every candidate in the keys' place; ▴, a pick or the letters going brings the keys back. */
    private fun expandPinyin(open: Boolean) {
        val shown = pinyinShown
        val opening = open && shown != null && shown.spelled.isNotEmpty() && menu.visibility != VISIBLE
        pinyinBar.expanded = opening
        if (opening) {
            pinyinGrid.layoutParams = pinyinGrid.layoutParams.apply { height = keys.menuHeight }
            pinyinGrid.show(shown!!.candidates); keys.visibility = GONE; pinyinGrid.visibility = VISIBLE
        } else if (pinyinGrid.visibility == VISIBLE) { pinyinGrid.visibility = GONE; keys.visibility = VISIBLE }
    }
    override fun toolsChanged() = strip.update()
    /** Mark a problem's note: shown while open (null hides it), redrawn as it changes. */
    fun note(note: NoteText?) = noteRow.show(note)
    fun noteChanged() = noteRow.changed()
    override fun keyGrid() = keys.letterGrid()
    fun notice(notice: StripNotice?) = strip.notice(notice)
    /** The strip's notice showing now, if any. */
    val shownNotice get() = strip.shownNotice
    /** Android's inline autofill suggestions (the service's own views) in the strip's word slots. */
    fun inlineSuggestions(unpinned: List<View>, pinned: List<View>) =
        strip.inlineSuggestions(unpinned, pinned)

    /** Emoji in place of the strip and the keys, the window's height unchanged (Gboard's panel
     * replaces its toolbar too); ABC brings both back. Never in the strip without keys, which has no page for it. */
    fun openEmoji() {
        if (compact || strip.recording) return
        closeMenu(); ime.engine.clearForDictation()
        strip.visibility = GONE; keys.openEmoji(strip.stripHeight)
    }
    /** Labs › Keyboard › Emoji search is open: Back leaves it. */
    val searchingEmoji get() = keys.emojiOpen && keys.searching
    fun closeEmoji() {
        if (!keys.emojiOpen) return
        keys.closeEmoji(); strip.visibility = VISIBLE; strip.update()
    }
    /** The menu takes the keys' height for the page, the number row included: opening it never resizes. */
    private fun resizeMenu() {
        val params = menu.layoutParams ?: return
        if (params.height == keys.menuHeight) return
        params.height = keys.menuHeight
        menu.layoutParams = params
    }
    fun openMenu() {
        if (compact || strip.recording) return
        expandPinyin(false)
        closeEmoji()
        resizeMenu()
        keys.visibility = GONE; menu.visibility = VISIBLE
        strip.choosing = true; strip.menuOpened(); menu.home(); strip.update()
    }
    fun openLanguageMenu() { openMenu(); menu.language() }
    /** The strip's Clipboard tool: the menu's Clipboard page, which going back closes. */
    fun openClipboard() { openMenu(); if (menu.visibility == VISIBLE) menu.clipboardPage(direct = true) }
    /** The strip's Macros tool (Labs › Keyboard › Macros): the menu's Macros page, which going back closes. */
    fun openMacros() { openMenu(); if (menu.visibility == VISIBLE) menu.macrosPage(direct = true) }
    fun openAccents(accents: List<String>, from: View) {
        openMenu(); if (menu.visibility != VISIBLE) return
        heldAt = IntArray(2).also(from::getLocationInWindow).let { intArrayOf(it[0] + from.width / 2, it[1] + from.height / 2) }
        menu.accents(accents) { accent -> closeMenu(); ime.engine.type(accent) }
    }
    fun backInMenu() { if (menu.visibility == VISIBLE) menu.back() }
    /** [configure] false: the caller sets typing up next (a new field), so the keys are drawn once. */
    fun closeMenu(configure: Boolean = true) {
        if (menu.visibility != VISIBLE) return
        menu.visibility = GONE; keys.visibility = VISIBLE
        strip.choosing = false; strip.menuClosed(); keys.refreshSpace()
        if (configure) ime.engine.configureTyping(keepWord = true)
        strip.update()
        // TalkBack's focus goes back to the key that was held, as on Gboard, not to the first suggestion.
        // By place: typing on a symbol page draws its keys again.
        val at = heldAt ?: return
        heldAt = null
        keys.doOnPreDraw {
            fun find(v: View): View? = if (v is KeyCap && v.isShown && Rect().also { v.getGlobalVisibleRect(it) }.contains(at[0], at[1])) v
                else (v as? ViewGroup)?.children?.firstNotNullOfOrNull(::find)
            find(keys)?.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        }
    }
    /** [note]: [hint] is a dictation's note, not the idle hint. */
    fun status(phase: SpeechPhase, hint: String, note: Boolean = false) {
        cue(this.phase, phase); this.phase = phase
        val idle = phase == SpeechPhase.Idle
        strip.prepare(phase, hint)
        if (!idle) { heldAt = null; closeMenu() }
        strip.status(phase, hint, menu.visibility == VISIBLE, note)
        besideMark.visibility = if (idle) VISIBLE else GONE
        besideCheck.visibility = if (idle) GONE else VISIBLE
        beside.contentDescription = context.getString(when {
            idle -> R.string.keyboard_hex
            phase == SpeechPhase.Transcribing -> R.string.keyboard_transcribing
            else -> R.string.keyboard_finish_dictation
        })
        // Keep the snapshotted paste language visible until this dictation has finished.
        if (idle) keys.refreshSpace()
        strip.update()
    }
    /** iPhone Hex's light tap as dictation starts; as the microphone closes (done, cancelled or failed), a
     * lighter tick that iPhone Hex doesn't have, so someone using TalkBack, which is quiet while Hex records,
     * feels both ends: a click and a tick, as Android's own pair for a gesture's start and end. */
    private fun cue(from: SpeechPhase, to: SpeechPhase) {
        fun recording(p: SpeechPhase) = p == SpeechPhase.Opening || p == SpeechPhase.Listening
        val cue = when {
            !recording(from) && recording(to) -> Tap.Start
            recording(from) && !recording(to) -> Tap.End
            else -> return
        }
        tap(context, ime.feedback.haptics, cue)
    }
    /** Labs › Keyboard › Hex key on the left changed: the strip moves its Hex key to that end. */
    fun hexKeySideChanged() = strip.placeHexKey()
    fun setLevel(value: Float) = strip.setLevel(value)
    fun flushRollover() = keys.flushRollover()
    fun cancelGestures() { strip.cancelGestures(); keys.cancelGestures() }
    /** The editor went away: the next one starts on the letters. */
    fun reset() { heldAt = null; closeMenu(); closeEmoji() }

    companion object {
        /** Labs › Keyboard › Hex button beside the keys: the least space beside the keys it shows in, its widest, and
         * its margin, in dp. */
        const val BESIDE_MIN = 72
        const val BESIDE_MAX = 160
        const val BESIDE_MARGIN = 8
    }
}
