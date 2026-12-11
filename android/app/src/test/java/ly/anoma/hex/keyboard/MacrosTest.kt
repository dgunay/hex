package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Labs › Keyboard › Macros' rules: what can be saved, the list's order, and the saved form read back. */
class MacrosTest {
    private val sign = Macro("Sign-off", "Thanks,\nSam")
    private val address = Macro("", "1 Main St\tApt 2")

    @Test fun aMacroIsSavedAsTypedAndReadsBackWhole() {
        val list = listOf(sign, address, Macro("Path", "C:\\Users\\n"))
        assertEquals(list, Macros.decode(Macros.encode(list)))
    }

    @Test fun nothingSavedIsAnEmptyList() {
        assertEquals(emptyList<Macro>(), Macros.decode(null))
        assertEquals(emptyList<Macro>(), Macros.decode(""))
    }

    @Test fun theNameTrimsButTheTextKeepsItsSpacing() {
        assertEquals(Macro("Sign off", "  Thanks,\n"), Macros.cleaned("  Sign   off ", "  Thanks,\n"))
    }

    @Test fun aMacroWithoutANameShowsItsFirstLine() {
        assertEquals("Sign-off", sign.label)
        assertEquals("Thanks,", Macro("", "\n  Thanks,\nSam").label)
    }

    @Test fun blankLongAndRepeatedTextsAreRefused() {
        assertEquals(Macros.Problem.Blank, Macros.problem(Macro("Name", " \n"), emptyList()))
        assertEquals(Macros.Problem.TooLong, Macros.problem(Macro("", "x".repeat(Macros.MAX_LENGTH + 1)), emptyList()))
        assertEquals(Macros.Problem.TooLong, Macros.problem(Macro("n".repeat(Macros.MAX_NAME + 1), "x"), emptyList()))
        assertEquals(Macros.Problem.Duplicate, Macros.problem(Macro("Other", sign.text), listOf(sign)))
        val full = List(Macros.LIMIT) { Macro("", "text $it") }
        assertEquals(Macros.Problem.Full, Macros.problem(Macro("", "one more"), full))
    }

    @Test fun editingAMacroKeepsItsPlace() {
        val list = listOf(sign, address)
        val changed = Macro("Sign-off", "Cheers,\nSam")
        assertNull(Macros.problem(changed, list, editing = 0))
        // Saving it unchanged is not a repeat of itself.
        assertNull(Macros.problem(sign, list, editing = 0))
        assertEquals(listOf(changed, address), Macros.saved(list, changed, editing = 0))
        // A full list still takes an edit.
        val full = List(Macros.LIMIT) { Macro("", "text $it") }
        assertNull(Macros.problem(Macro("", "new"), full, editing = 3))
    }

    @Test fun upMovesOnePlaceAndTheFirstStays() {
        val third = Macro("", "third")
        assertEquals(listOf(sign, third, address), Macros.movedUp(listOf(sign, address, third), 2))
        assertEquals(listOf(sign, address), Macros.movedUp(listOf(sign, address), 0))
        assertEquals(listOf(address), Macros.removed(listOf(sign, address), 0))
    }

    @Test fun aClipJoinsTheEndOnceUnnamed() {
        val list = Macros.fromClip(listOf(sign), "copied text")
        assertEquals(listOf(sign, Macro("", "copied text")), list)
        assertEquals(list, Macros.fromClip(list, "copied text"))
    }

    @Test fun aSavedListDropsWhatCouldNotBeSavedNow() {
        val saved = Macros.encode(listOf(sign, Macro("", "  "), Macro("Again", sign.text))) + "\nnot a macro line"
        assertEquals(listOf(sign), Macros.decode(saved))
    }
}
