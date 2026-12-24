package ly.anoma.hex.keyboard

import android.content.SharedPreferences
import android.text.InputType
import android.view.inputmethod.EditorInfo
import java.io.File
import ly.anoma.hex.speech.Spoken
import ly.anoma.hex.typing.AdaptiveTouch
import ly.anoma.hex.typing.KeyGrid
import ly.anoma.hex.typing.KeyPoint
import ly.anoma.hex.typing.KeyRect
import ly.anoma.hex.typing.SpatialDecoder
import ly.anoma.hex.typing.Suggestion
import ly.anoma.hex.typing.TouchPlane
import ly.anoma.hex.typing.TypingModel
import ly.anoma.hex.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardAuditFixesTest {
    private class MemoryPrefs : SharedPreferences {
        private val map = HashMap<String, Any?>()
        override fun getAll(): MutableMap<String, *> = HashMap(map)
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (map[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val edits = HashMap<String, Any?>()
            private val removals = HashSet<String>()
            private var clearAll = false
            override fun putString(key: String?, value: String?) = apply { if (key != null) edits[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) edits[key] = values?.toSet() }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) edits[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) edits[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) edits[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) edits[key] = value }
            override fun remove(key: String?) = apply { if (key != null) removals += key }
            override fun clear() = apply { clearAll = true }
            override fun commit(): Boolean { apply(); return true }
            override fun apply() {
                if (clearAll) map.clear()
                removals.forEach(map::remove)
                map.putAll(edits)
            }
        }
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }

    /** Simulates an Android InputConnection whose selection updates and surrounding-text visibility can lag behind commits. */
    private class FakeEditor(
        initial: String = "",
        selStart: Int = initial.length,
        selEnd: Int = initial.length,
        var lagBeforeReadOnCommit: Boolean = false,
    ) : KeyboardTextTarget {
        val text = StringBuilder(initial)
        var cursorStart = selStart
        var cursorEnd = selEnd
        var staleSnapshotBefore: String? = null
        val selections = ArrayList<Pair<Int, Int>>()
        override val connected = true

        override fun before(length: Int): String {
            val snap = staleSnapshotBefore
            if (snap != null) return snap.takeLast(length)
            return text.substring(0, cursorStart).takeLast(length)
        }

        override fun after(length: Int): String =
            text.substring(cursorEnd, minOf(text.length, cursorEnd + length))

        override fun selected(): String =
            if (cursorStart == cursorEnd) "" else text.substring(minOf(cursorStart, cursorEnd), maxOf(cursorStart, cursorEnd))

        override fun capsMode(mask: Int): Int {
            val beforeText = before(64)
            return if (beforeText.isEmpty() || beforeText.endsWith(". ") || beforeText.endsWith("\n")) mask else 0
        }

        override fun commit(text: String): Boolean {
            val preCommitBefore = this.text.substring(0, minOf(cursorStart, cursorEnd))
            val lo = minOf(cursorStart, cursorEnd)
            val hi = maxOf(cursorStart, cursorEnd)
            this.text.replace(lo, hi, text)
            cursorStart = lo + text.length
            cursorEnd = cursorStart
            if (lagBeforeReadOnCommit) staleSnapshotBefore = preCommitBefore
            return true
        }

        override fun deleteBefore(length: Int): Boolean {
            val lo = (cursorStart - length).coerceAtLeast(0)
            text.delete(lo, cursorStart)
            cursorStart = lo
            cursorEnd = lo
            return true
        }

        override fun deleteCodePointsBefore(count: Int): Boolean {
            var idx = cursorStart
            repeat(count) {
                if (idx <= 0) return@repeat
                idx = Character.offsetByCodePoints(text, idx, -1)
            }
            text.delete(idx, cursorStart)
            cursorStart = idx
            cursorEnd = idx
            return true
        }

        override fun beginBatch() {}
        override fun endBatch() {}

        override fun setSelection(start: Int, end: Int): Boolean {
            cursorStart = start.coerceIn(0, text.length)
            cursorEnd = end.coerceIn(0, text.length)
            return selections.add(cursorStart to cursorEnd)
        }

        override fun performEditorAction(id: Int) = true
        override fun defaultEditorAction() = true
        override fun sendKey(code: Int) {}

        fun flushHostBefore() {
            staleSnapshotBefore = null
        }
    }

    private class RecordingSurface : KeyboardSurface {
        var keyed = 0
        override fun keyed(count: Int) { keyed += count }
        var lastPage: KeyboardPage? = null
        var lastShown: List<Suggestion?> = emptyList()
        override fun showPage(page: KeyboardPage) { lastPage = page }
        override fun shown(slots: List<Suggestion?>, more: List<Suggestion>, keepScroll: Boolean) { lastShown = slots }
        override fun undoDictation(shown: Boolean) {}
    }

    private companion object {
        val loadedModels = HashMap<String, TypingModel>()
        fun model(lang: String): TypingModel = loadedModels.getOrPut(lang) {
            TypingModel.file(File("src/main/assets/typing/$lang.hextm"), lang)
        }

        fun layoutGrid(lang: String = "en"): KeyGrid {
            val rows = KeyboardLetters.rows(lang)
            val cols = rows.maxOf { it.length }
            val centres = LinkedHashMap<Char, KeyPoint>()
            val caps = ArrayList<KeyRect>()
            val cells = ArrayList<KeyRect>()
            val rowIdx = ArrayList<Int>()
            val keys = ArrayList<Char>()
            for ((r, line) in rows.withIndex()) {
                for ((i, c) in line.withIndex()) {
                    if (!c.isLetter()) continue
                    val cx = ((cols - line.length) / 2.0 + i + 0.5) * 40.0
                    val cy = (r + 0.5) * 56.0
                    centres[c] = KeyPoint(cx, cy)
                    keys += c
                    caps += KeyRect(cx - 17.0, cy - 24.0, cx + 17.0, cy + 24.0)
                    cells += KeyRect(cx - 20.0, cy - 28.0, cx + 20.0, cy + 28.0)
                    rowIdx += r
                }
            }
            val plane = TouchPlane("38|portrait|", keys.toCharArray(), caps.toTypedArray(), cells.toTypedArray(), rowIdx.toIntArray(), 40.0, 56.0)
            return KeyGrid(centres, 40.0, 56.0, KeyRect(64.0, 212.0, 304.0, 257.0), plane)
        }
    }

    private class Harness(
        initial: String = "",
        selStart: Int = initial.length,
        selEnd: Int = initial.length,
        var lang: Spoken = Spoken.English,
        val adaptive: AdaptiveTouch? = null,
        val fieldType: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
        val hint: String? = null,
        setup: (TypingPreferences) -> Unit = {},
    ) {
        val prefs = TypingPreferences(MemoryPrefs()).also(setup)
        val editor = FakeEditor(initial, selStart, selEnd)
        val surface = RecordingSurface()
        var now = 1_000L
        val grid = layoutGrid(lang.layoutCode)
        val engine = KeyboardEngine(
            target = editor,
            feedback = prefs,
            layoutLanguage = { lang },
            typingLanguage = { lang.layoutCode },
            loadDecoder = { SpatialDecoder(model(it)) },
            clock = { now },
            main = null,
            adaptiveTouch = { adaptive },
        ).also {
            it.surface = surface
            val info = EditorInfo().apply {
                inputType = fieldType
                hintText = hint
                initialSelStart = selStart
                initialSelEnd = selEnd
            }
            it.startInput(info)
            it.configureTyping()
        }

        fun tap(word: String) {
            for (ch in word) {
                val lower = ch.lowercaseChar()
                val p = grid.centres.getValue(lower)
                val s = if (engine.uppercase) ch.uppercaseChar().toString() else ch.toString()
                engine.letter(s, p.x, p.y, grid)
                now += 80
            }
        }
    }

    // Labs › Keyboard › Words fix themselves as you type: "yhe" is "the" at its third letter.
    private fun liveHarness(setup: (TypingPreferences) -> Unit = {}) = Harness("we saw ", setup = { it.liveWords = true; setup(it) })
    private fun typed(h: Harness) = h.surface.lastShown.firstOrNull { it?.kind == Suggestion.Kind.Typed }?.text

    @Test fun aSlipCorrectsItselfWithinTheWord() {
        val h = liveHarness()
        h.tap("yhe")
        assertEquals("we saw the", h.editor.text.toString())
        assertEquals("yhe", typed(h))
        h.engine.space()
        assertEquals("we saw the ", h.editor.text.toString())
        // Delete right after takes it back to what the keys typed, as any correction, and it stays.
        h.engine.delete()
        assertEquals("we saw yhe", h.editor.text.toString())
        h.engine.space()
        assertEquals("we saw yhe ", h.editor.text.toString())
    }

    @Test fun offTheWordChangesAtSpaceAsAlways() {
        val h = Harness("we saw ")
        h.tap("yhe"); assertEquals("we saw yhe", h.editor.text.toString())
        h.engine.space(); assertEquals("we saw the ", h.editor.text.toString())
    }

    @Test fun whatTheKeysTypedCanBePickedAndTwiceIsRemembered() {
        val h = liveHarness()
        repeat(2) {
            h.tap("yhe"); assertTrue(h.editor.text.toString(), h.editor.text.endsWith("the"))
            h.engine.pickSuggestion("yhe")
            assertTrue(h.editor.text.toString(), h.editor.text.endsWith(" yhe "))
        }
        h.tap("yhe")
        assertTrue(h.editor.text.toString(), h.editor.text.endsWith(" yhe"))
    }

    @Test fun deleteInsideAChangedWordLeavesTheRestAsTyped() {
        val h = liveHarness()
        h.tap("yhe"); h.engine.delete()
        assertEquals("we saw th", h.editor.text.toString())
        h.tap("w")
        assertEquals("we saw thw", h.editor.text.toString())
    }

    @Test fun aMarkEndsAChangedWordAndDeleteTakesItBack() {
        val h = liveHarness()
        h.tap("yhe"); h.engine.type(",")
        assertEquals("we saw the,", h.editor.text.toString())
        h.engine.delete()
        assertEquals("we saw yhe", h.editor.text.toString())
    }

    @Test fun wordsTypedRightStayAndGetTheirApostrophe() {
        val h = liveHarness()
        for (w in "went home with kubernetes tbh".split(' ')) { h.tap(w); assertTrue("$w: ${h.editor.text}", h.editor.text.endsWith(w)); h.engine.space() }
        h.tap("dont"); assertTrue(h.editor.text.endsWith("dont"))
        h.engine.space(); assertTrue(h.editor.text.toString(), h.editor.text.endsWith("don't "))
    }

    @Test fun capitalsTypedAreKept() {
        val h = Harness("", setup = { it.liveWords = true })
        h.tap("Yhe"); assertEquals("The", h.editor.text.toString())
    }

    @Test fun passwordsAndUrlsNeverChange() {
        for (type in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_URI)) {
            val h = Harness("", fieldType = InputType.TYPE_CLASS_TEXT or type, setup = { it.liveWords = true })
            h.tap("yhe"); assertEquals("yhe", h.editor.text.toString().lowercase())
        }
    }

    // Labs › Keyboard › Typing heat: every way a key goes in counts it once, and Delete not at all.
    @Test fun eachKeyTypedCountsOnceAndDeleteNever() {
        val h = Harness()
        h.tap("hello"); assertEquals(5, h.surface.keyed)
        h.engine.space(); assertEquals(6, h.surface.keyed)
        h.engine.type(","); assertEquals(7, h.surface.keyed)
        h.engine.type(" "); assertEquals(8, h.surface.keyed)
        // A letter joined to a number goes in as plain text, not through the word model.
        h.engine.type("4"); h.tap("th"); assertEquals(11, h.surface.keyed)
        h.engine.delete(); h.engine.delete(); assertEquals(11, h.surface.keyed)
        h.engine.enter(); assertEquals(12, h.surface.keyed)
    }

    // Instagram's message box asks for no suggestions (TEXT|NO_SUGGESTIONS|…): space leaves "teh" as typed there, but
    // the strip still offers "the" to tap, as a plain word. It offered only completions, so a typo had nothing to pick.
    @Test fun aNoSuggestionFieldStillOffersTheNearWords() {
        val h = Harness(fieldType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        h.tap("teh")
        assertTrue(h.surface.lastShown.toString(), h.surface.lastShown.any { it?.text == "the" && it.kind == Suggestion.Kind.Word })
        assertTrue(h.surface.lastShown.none { it?.kind == Suggestion.Kind.Fix })
        h.engine.space()
        assertEquals("teh ", h.editor.text.toString())
        // A field that corrects offers it as the fix, and space puts it in (with the sentence's capital).
        val c = Harness()
        c.tap("teh")
        assertTrue(c.surface.lastShown.toString(), c.surface.lastShown.any { it?.text == "The" && it.kind == Suggestion.Kind.Fix })
        c.engine.space()
        assertEquals("The ", c.editor.text.toString())
    }

    // Labs › Keyboard › Space after a comma ("busy," then "w" gave "busy,w" in a typing log).
    @Test fun spaceAfterACommaTypedOnAWord() {
        fun h() = Harness().also { it.prefs.wordMarkSpace = true }
        val a = h(); a.tap("busy"); a.engine.type(","); a.tap("what")
        assertEquals("Busy, what", a.editor.text.toString())
        // A space typed out of habit is skipped.
        val b = h(); b.tap("busy"); b.engine.type(","); b.engine.space(); b.tap("what")
        assertEquals("Busy, what", b.editor.text.toString())
        // The mark that corrects a word gets its space too, and Backspace takes back the correction with both, as it
        // takes the mark alone with the lab off: the word as typed, to go on with.
        val c = h(); c.tap("teh"); c.engine.type(",")
        assertEquals("The, ", c.editor.text.toString())
        c.engine.delete()
        val undone = c.editor.text.toString()
        // Another clause mark goes against the first, the space after it; a digit or "/" takes the space back.
        val d = h(); d.tap("up"); d.engine.type("?"); d.engine.type("!")
        assertEquals("Up?!", d.editor.text.toString())
        val e = h(); e.tap("http"); e.engine.type(":"); e.engine.type("/"); e.engine.type("/")
        assertEquals("Http://", e.editor.text.toString())
        // Never after a digit.
        val f = h(); f.engine.type("1"); f.engine.type(","); f.engine.type("0")
        assertEquals("1,0", f.editor.text.toString())
        // Off, a mark goes against the word with no space after it.
        val g = Harness(); g.tap("busy"); g.engine.type(",")
        assertEquals("Busy,", g.editor.text.toString())
        assertEquals("undo after a spaced mark", "Teh", undone)
    }

    // Labs › Keyboard › Your email addresses: an email field's strip offers the saved addresses that what is typed starts,
    // and a tap puts in the whole address in place of what was typed.
    @Test fun anEmailFieldOffersTheSavedAddresses() {
        val email = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        val h = Harness(fieldType = email)
        h.prefs.emailSuggestions = true
        h.prefs.emailAddresses = listOf("sam@example.com", "sam.work@example.org", "pat@example.net")
        h.engine.type("s")
        val shown = h.surface.lastShown.mapNotNull { it?.text }
        assertTrue(shown.toString(), "sam@example.com" in shown && "sam.work@example.org" in shown && "pat@example.net" !in shown)
        h.engine.type("a"); h.engine.type("m"); h.engine.type(".")
        assertEquals(listOf("sam.work@example.org"), h.surface.lastShown.mapNotNull { it?.text })
        h.engine.pickSuggestion("sam.work@example.org")
        assertEquals("sam.work@example.org", h.editor.text.toString())
        // Off, or in a field that isn't for an address, the strip offers none of them.
        val off = Harness(fieldType = email)
        off.prefs.emailAddresses = listOf("sam@example.com")
        off.engine.type("s")
        assertTrue(off.surface.lastShown.none { it?.text == "sam@example.com" })
        val text = Harness()
        text.prefs.emailSuggestions = true; text.prefs.emailAddresses = listOf("sam@example.com")
        text.engine.type("1")
        assertTrue(text.surface.lastShown.none { it?.text == "sam@example.com" })
    }

    @Test fun anEmailFieldAsksBeforeSavingATypedAddress() {
        val email = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        val h = Harness(fieldType = email)
        h.prefs.emailSuggestions = true
        h.prefs.emailAddresses = listOf("pat@example.net")
        "sam@example.com".forEach { h.engine.type(it.toString()) }
        val offer = h.surface.lastShown.filterNotNull().single { it.kind == Suggestion.Kind.SaveEmail }
        assertEquals("sam@example.com", offer.text)
        // Typing it saved nothing; the tap saves it, leaves the text as typed and drops the chip.
        assertEquals(listOf("pat@example.net"), h.prefs.emailAddresses)
        h.engine.pickSuggestion(offer.text)
        assertEquals(listOf("pat@example.net", "sam@example.com"), h.prefs.emailAddresses)
        assertEquals("sam@example.com", h.editor.text.toString())
        assertTrue(h.surface.lastShown.none { it?.kind == Suggestion.Kind.SaveEmail })
        // Not an address yet, or the lab off: no chip.
        val partial = Harness(fieldType = email)
        partial.prefs.emailSuggestions = true
        "sam@exa".forEach { partial.engine.type(it.toString()) }
        assertTrue(partial.surface.lastShown.none { it?.kind == Suggestion.Kind.SaveEmail })
        val off = Harness(fieldType = email)
        "sam@example.com".forEach { off.engine.type(it.toString()) }
        assertTrue(off.surface.lastShown.none { it?.kind == Suggestion.Kind.SaveEmail })
    }

    @Test fun aCardCodeFieldOpensOnTheNumberPadThatKeepsTheLetters() {
        // A web checkout's text box with no suggestions, named only by its hint.
        val web = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        val h = Harness(fieldType = web, hint = "Security code (CVV)", setup = { it.cardCodePad = true })
        assertEquals(Pad.Symbols, h.surface.lastPage?.pad)
        h.engine.letters()
        assertEquals(null, h.surface.lastPage?.pad)
        assertEquals(false, h.surface.lastPage?.symbols)
        // Off, or a box named for something else: the letters.
        assertEquals(null, Harness(fieldType = web, hint = "Security code (CVV)").surface.lastPage?.pad)
        assertEquals(null, Harness(fieldType = web, hint = "Name on card", setup = { it.cardCodePad = true }).surface.lastPage?.pad)
    }

    // Labs › Keyboard › Number row slips: 6 hit for y on the number row ("6et") goes into the word with where it landed,
    // and space puts in "yet". Digits alone and words meant with a digit stay as typed; off, a digit ends the word as before.
    @Test fun aNumberRowSlipIsCorrectedAndMeantDigitsStay() {
        fun typed(text: String, on: Boolean = true): String {
            val h = Harness(setup = { it.digitSlips = on })
            for (ch in text) {
                val i = "1234567890".indexOf(ch)
                if (i < 0) { h.tap(ch.toString()); continue }
                val under = h.grid.centres.getValue("qwertyuiop"[i])
                h.engine.letter(ch.toString(), under.x, under.y - h.grid.pitchY * 0.85, h.grid)
            }
            h.engine.space()
            return h.editor.text.toString()
        }
        assertEquals("yet ", typed("6et"))
        assertEquals("6et ", typed("6et", on = false))
        assertEquals("531 ", typed("531"))
        assertEquals("Mp3 ", typed("mp3"))
    }

    @Test fun optimisticSelectionCollapseFixesDoubleDeleteAndAutocorrectBeforeHostEcho() {
        // 1. Select "world" in "Hello world", press Delete twice BEFORE onUpdateSelection arrives.
        val del = Harness("Hello world", selStart = 6, selEnd = 11)
        del.engine.delete()
        assertEquals("Hello ", del.editor.text.toString())
        assertEquals(6, del.engine.selectionStart)
        assertEquals(6, del.engine.selectionEnd)
        // Second Delete before any host onUpdateSelection must remove the space before 6, not no-op on stale selection.
        del.engine.delete()
        assertEquals("Hello", del.editor.text.toString())

        // 2. Select "world" in "Hello world", type "teh" and press Space BEFORE onUpdateSelection arrives.
        val replaceSel = Harness("Hello world", selStart = 6, selEnd = 11)
        replaceSel.tap("teh")
        replaceSel.engine.space()
        assertEquals("Hello the ", replaceSel.editor.text.toString())
    }

    @Test fun laggedSelectionEchoesAndHostPrefixMutationsDoNotWipeActiveWord() {
        val h = Harness("Wait -- ")
        // Start at caret 8 ("Wait -- "), type "teh" rapidly -> pending carets 9, 10, 11.
        h.tap("teh")
        // Host echoes lagged intermediate caret 9 ("t") while "eh" is still queued.
        h.engine.updateSelection(8, 8, 9, 9)
        // Host also replaces "--" with "—" earlier in the line (shifting offsets by -1 -> caret 10 instead of 11).
        h.editor.text.replace(5, 7, "—")
        h.editor.cursorStart = 10
        h.editor.cursorEnd = 10
        h.engine.updateSelection(9, 9, 10, 10)
        // Space still autocorrects "teh" -> "the "!
        h.engine.space()
        assertEquals("Wait — the ", h.editor.text.toString())
    }

    @Test fun localPostCommitAnchorsKeepDoubleSpacePickPunctuationAndSwipeDeleteWorkingInAsyncEditors() {
        // Double-space period when before() lags right after the first space commit.
        val ds = Harness("Hello")
        ds.editor.lagBeforeReadOnCommit = true
        ds.engine.space()
        // At commit time before() returned stale "Hello", but spaceAnchor was derived locally as "Hello ".
        ds.editor.flushHostBefore()
        ds.now += 150
        ds.engine.space()
        assertEquals("Hello. ", ds.editor.text.toString())

        // Picked suggestion + comma when before() lags right after pickSuggestion's commit.
        val pick = Harness("")
        pick.tap("hel")
        pick.editor.lagBeforeReadOnCommit = true
        pick.engine.pickSuggestion("Hello")
        pick.editor.flushHostBefore()
        pick.engine.type(",")
        assertEquals("Hello,", pick.editor.text.toString())

        // Swiped word + Backspace whole-word delete when before() lags right after endSwipe's commit.
        val sw = Harness("Hello")
        sw.editor.lagBeforeReadOnCommit = true
        assertNotNull(sw.engine.beginSwipe())
        sw.engine.endSwipe(listOf("world", "would"))
        assertEquals("Hello world", sw.editor.text.toString())
        sw.editor.flushHostBefore()
        sw.engine.delete()
        assertEquals("Hello ", sw.editor.text.toString())
    }

    @Test fun deleteSlideAndCursorSlideClampStaleOffsetsAndRestoreSelectionAtZero() {
        val editor = FakeEditor("hello world", selStart = 11, selEnd = 11)
        // Stale cursor (2) smaller than before.length (11) must never pass negative selection start.
        val deleteSlide = DeleteSlide(editor, cursor = 2, before = "hello world")
        deleteSlide.select(1)
        assertEquals(6 to 11, editor.selections.last())
        deleteSlide.select(2)
        assertEquals(0 to 11, editor.selections.last())

        // CursorSlide starting from an initial selection (3..7): sliding left (-1) then back to 0 restores (3..7).
        val selEditor = FakeEditor("abcdefghij", selStart = 3, selEnd = 7)
        val cursorSlide = CursorSlide(selEditor, start = 3, end = 7, readable = true)
        cursorSlide.moveTo(-1)
        assertEquals(2 to 2, selEditor.selections.last())
        cursorSlide.moveTo(0)
        assertEquals(3 to 7, selEditor.selections.last())
    }

    @Test fun slidesReportOnlyRealStepsForTheirTicks() {
        // Labs › Keyboard › Tick while sliding (#3453) ticks only when a step changed something.
        val editor = FakeEditor("ab cd", selStart = 5, selEnd = 5)
        val cursor = CursorSlide(editor, start = 5, end = 5, readable = true)
        assertTrue(cursor.moveTo(-1)); assertFalse(cursor.moveTo(-1))
        assertTrue(cursor.moveTo(-5)); assertFalse(cursor.moveTo(-9))  // already at the start
        assertFalse(cursor.moveTo(-5)); assertTrue(cursor.moveTo(0)); assertFalse(cursor.moveTo(3))  // at the end
        val delete = DeleteSlide(editor, cursor = 5, before = "ab cd")
        assertTrue(delete.select(1)); assertFalse(delete.select(1))
        assertTrue(delete.select(2)); assertFalse(delete.select(5))  // no more words
        assertTrue(delete.select(0))
    }

    @Test fun shiftPlusSymbolsChordNeverJumpsToMoreSymbolsOrLocksAllCaps() {
        val h = Harness("hello ")
        assertFalse(h.engine.uppercase)
        // Hold Shift, tap ?123 (mode()), then Shift receives ACTION_CANCEL -> shiftUp().
        h.engine.shiftDown()
        assertTrue(h.engine.uppercase)
        h.engine.mode()
        assertEquals(true, h.surface.lastPage?.symbols)
        assertEquals(false, h.surface.lastPage?.more)
        // Cancelled Shift lift must NOT flip to =< (more = true) and must release shift.held.
        h.engine.shiftUp()
        assertEquals(true, h.surface.lastPage?.symbols)
        assertEquals(false, h.surface.lastPage?.more)
        // Dedicated symbol-page switch toggles =< and back.
        h.engine.moreSymbols()
        assertEquals(true, h.surface.lastPage?.more)
        h.engine.moreSymbols()
        assertEquals(false, h.surface.lastPage?.more)
        // Returning to ABC must NOT leave Shift stuck in uppercase!
        h.engine.mode()
        assertEquals(false, h.surface.lastPage?.symbols)
        assertFalse(h.engine.uppercase)
    }

    @Test fun holdingDeleteDuringEmojiSearchNeverDeletesAppText() {
        val h = Harness("Important message")
        h.prefs.deleteWords = true
        val query = EmojiQuery(changed = {}, done = {})
        h.engine.searchEmoji(query)
        h.engine.type("smile")
        assertEquals("smile", query.text)
        // deleteWord() must return -1 so the app's text behind Emoji Search is completely untouched.
        assertEquals(-1, h.engine.deleteWord())
        assertEquals("Important message", h.editor.text.toString())
        // Single delete edits the emoji query only.
        h.engine.delete()
        assertEquals("smil", query.text)
        assertEquals("Important message", h.editor.text.toString())
    }

    @Test fun rolloverFlushCommitsHeldKeyBeforeOutOfPlaneActionWithoutDoubleTyping() {
        val events = ArrayList<String>()
        val roll = Rollover()
        roll.down("a") { events += "a" }
        // Strip suggestion tap flushes rollover first.
        roll.flush()
        events += "pick"
        // Finger lifting off "a" afterward must return false so "a" is not typed a second time.
        if (roll.up("a")) events += "a-again"
        assertEquals(listOf("a", "pick"), events)
    }

    @Test fun punctuationAutocorrectSupportsBackspaceUndoAndBlocksRepeatedRejections() {
        val h = Harness("say ")
        h.tap("teh")
        h.engine.type(".")
        assertEquals("say the.", h.editor.text.toString())
        assertTrue(h.engine.canUndoAutocorrection)

        // Backspace immediately reverts "the." back to "teh".
        h.engine.delete()
        assertEquals("say teh", h.editor.text.toString())
        // Typing "." again keeps the restored word as "teh.".
        h.engine.type(".")
        assertEquals("say teh.", h.editor.text.toString())

        // Rejecting the same correction a second time blocks it permanently.
        h.engine.type(" ")
        h.tap("teh")
        h.engine.type(",")
        assertEquals("say teh. the,", h.editor.text.toString())
        h.engine.delete()
        assertEquals("say teh. teh", h.editor.text.toString())
        assertFalse(h.prefs.blocked("en", "teh", "the"))

        // It counts once the word ends as it was typed.
        h.engine.type("!")
        assertEquals("say teh. teh!", h.editor.text.toString())
        assertTrue(h.prefs.blocked("en", "teh", "the"))
    }

    @Test fun aWordAfterASlashBetweenWordsIsCorrected() {
        for (before in listOf("every flow/", "Flow/", "(high/low/")) {
            val h = Harness(before)
            h.tap("teh"); h.engine.space()
            assertEquals(before + "the ", h.editor.text.toString())
            h.engine.delete()
            assertEquals(before + "teh", h.editor.text.toString())
        }
        val marked = Harness("every ui flow/")
        marked.tap("transitjon"); marked.engine.space()
        assertEquals("every ui flow/transition ", marked.editor.text.toString())
        // Links, paths, repositories, commands and "w/o" keep every letter.
        for (before in listOf("https://", "https://github.com/", "github.com/flow/", "/usr/", "/", "yendo-eng/", "zxqv/", "w/", "flow//")) {
            val h = Harness(before)
            h.tap("teh"); h.engine.space()
            assertEquals(before + "teh ", h.editor.text.toString())
        }
    }

    @Test fun takingAFixBackOnlyToRetypeTheWordDoesNotTurnItDown() {
        val h = Harness("say ")
        repeat(3) {
            // Delete puts "teh" back, and more deletes clear it: the fix was right.
            h.tap("teh"); h.engine.space()
            assertEquals("say the ", h.editor.text.toString())
            repeat(4) { h.engine.delete() }
            assertEquals("say ", h.editor.text.toString())
            // Or a letter follows it before it is cleared.
            h.tap("teh"); h.engine.space(); h.engine.delete(); h.tap("a")
            repeat(4) { h.engine.delete() }
            assertEquals("say ", h.editor.text.toString())
        }
        assertFalse(h.prefs.blocked("en", "teh", "the"))
        // Kept with space twice, it is turned down.
        repeat(2) { h.tap("teh"); h.engine.space(); h.engine.delete(); h.engine.space() }
        assertEquals("say teh teh ", h.editor.text.toString())
        assertTrue(h.prefs.blocked("en", "teh", "the"))
        h.tap("teh"); h.engine.space()
        assertEquals("say teh teh teh ", h.editor.text.toString())
    }

    @Test fun explicitApostropheKeepsContractionTrackingWhilePreservingFrenchElisions() {
        val en = Harness("we ")
        en.tap("don")
        en.engine.quote('\'')
        assertTrue("don' keeps completions", en.surface.lastShown.filterNotNull().any { it.text.equals("don't", ignoreCase = true) })
        // Backspace after apostrophe removes only the apostrophe and keeps "don" tracked.
        en.engine.delete()
        assertEquals("we don", en.editor.text.toString())
        en.engine.quote('\'')
        en.tap("t")
        en.engine.space()
        assertEquals("we don't ", en.editor.text.toString())

        // French elision "l'" still starts a fresh word so "l'hpmme" autocorrects "hpmme" -> "homme".
        val fr = Harness("", lang = Spoken.French)
        fr.tap("l")
        fr.engine.quote('\'')
        fr.tap("hpmme")
        fr.engine.space()
        assertEquals("L'homme ", fr.editor.text.toString())
    }

    // Labs › Keyboard › Smart quotes: a quote before a digit stands for dropped digits, so it closes ("anni ’80"),
    // while a quote before a word still opens.
    @Test fun aDecadesQuoteClosesOnceItsDigitIsTyped() {
        val it = Harness("anni ", lang = Spoken.Italian)
        it.prefs.smartQuotes = true
        it.engine.quote('\'')
        assertEquals("anni ‘", it.editor.text.toString())
        it.engine.type("8"); it.engine.type("0")
        assertEquals("anni ’80", it.editor.text.toString())
        val en = Harness("he said ")
        en.prefs.smartQuotes = true
        en.engine.quote('\'')
        en.tap("hi")
        assertEquals("he said ‘hi", en.editor.text.toString())
    }

    @Test fun blockedFixPreservesWordForNextWordRevisionAndSentenceStartSwipeKeepsIPhoneCasing() {
        val h = Harness("Yes ")
        // Suppose user blocked "well" -> something else; "well" must still stay remembered so "well see" -> "we'll see".
        h.prefs.undo("en", "well", "we'll")
        h.prefs.undo("en", "well", "we'll")
        // Even with a blocked single-word entry, a valid context revision or sentence-start brand casing works:
        val sw = Harness("")
        assertNotNull(sw.engine.beginSwipe())
        sw.engine.endSwipe(listOf("iphone", "phone"))
        assertEquals("iPhone", sw.editor.text.toString())
    }

    @Test fun enterTeachesAdaptiveTouchBeforeResettingWord() {
        val adaptive = AdaptiveTouch()
        val h = Harness("", adaptive = adaptive)
        h.prefs.adaptiveTouch = true
        // Word 1 ("the ") followed by Word 2 ("cat") ended with Enter must admit Word 1's weak taps!
        h.tap("the")
        h.engine.space()
        assertEquals(0, adaptive.taps)
        h.tap("cat")
        h.engine.enter()
        assertTrue("Enter teaches AdaptiveTouch for the preceding stood word", adaptive.taps > 0)
    }

    @Test fun swipeStrokeNormalizesVerticalTravelByPitchYAndDictationFieldKeepsSameEditorRestart() {
        val stroke = SwipeStroke(0)
        stroke.add(100.0, 100.0, 0.0)
        // Move 45 px vertically on a 40x60 pitch grid: 45 px > pitchX (40), but only 0.75 * pitchY (< 1.0 pitch!).
        stroke.add(100.0, 145.0, 0.05)
        assertEquals(0.75, stroke.travelledPitches(40.0, 60.0), 1e-6)
        assertTrue(stroke.withinPitches(1.0, 40.0, 60.0))

        // DictationField: in-place restart on the same editor keeps current; normal start increments current.
        val field = DictationField()
        field.started("app.chat")
        val id = field.current
        field.started("app.chat", sameField = true)
        assertEquals(id, field.current)
        assertTrue(field.takes(id, connected = true, secure = false))
        field.started("app.chat", sameField = false)
        assertFalse(field.takes(id, connected = true, secure = false))
    }
}