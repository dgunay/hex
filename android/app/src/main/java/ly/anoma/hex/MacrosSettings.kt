package ly.anoma.hex

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ly.anoma.hex.keyboard.ClipboardRules
import ly.anoma.hex.keyboard.Macros
import ly.anoma.hex.typing.TypingPreferences

/** Labs › Keyboard › Macros' list: a name (optional) and a text to add, and the macros below in the order the keyboard
 * shows them. Tapping one loads it into the fields to change, and Save puts it back in its place; Up moves it one place
 * nearer the top, Remove deletes it. Plain text only: what is saved is pasted exactly, line breaks and all. */
@Composable
internal fun MacroListPage(typing: TypingPreferences, revision: Int) {
    val list = remember(revision) { typing.macroList }
    var name by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Int?>(null) }
    var problem by remember { mutableStateOf<Macros.Problem?>(null) }
    fun reset() { name = ""; text = ""; editing = null; problem = null }
    Label(stringResource(R.string.macros_intro), muted = true, size = 14, lines = Int.MAX_VALUE)
    Card {
        Field(name, stringResource(R.string.macros_name_hint)) { name = it; problem = null }
        Rule()
        Field(text, stringResource(R.string.macros_text_hint), singleLine = false) { text = it; problem = null }
        Rule()
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Label(problem?.let { stringResource(problemText(it)) } ?: "", muted = true, size = 13, lines = 3, mod = Modifier.weight(1f))
            if (editing != null) Action(stringResource(R.string.macros_cancel)) { reset() }
            Action(stringResource(if (editing != null) R.string.macros_save else R.string.macros_add)) {
                val macro = Macros.cleaned(name, text)
                problem = Macros.problem(macro, list, editing)
                if (problem == null) { typing.macroList = Macros.saved(list, macro, editing); reset() }
            }
        }
    }
    if (list.isNotEmpty()) Card {
        list.forEachIndexed { index, macro ->
            if (index != 0) Rule()
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = stringResource(R.string.macros_edit)) {
                    name = macro.name; text = macro.text; editing = index; problem = null
                }.padding(vertical = 10.dp)) {
                    if (macro.name.isNotBlank()) Label(macro.name, weight = FontWeight.Medium)
                    Label(ClipboardRules.preview(macro.text), muted = macro.name.isNotBlank(),
                        size = if (macro.name.isNotBlank()) 14 else 16, lines = 2)
                }
                if (index > 0) Action(stringResource(R.string.macros_up)) {
                    typing.macroList = Macros.movedUp(list, index)
                    editing = editing?.let { if (it == index) index - 1 else if (it == index - 1) index else it }
                }
                Action(stringResource(R.string.macros_remove)) {
                    typing.macroList = Macros.removed(list, index)
                    if (editing == index) reset() else editing = editing?.let { if (it > index) it - 1 else it }
                }
            }
        }
    }
}

@Composable internal fun Field(value: String, hint: String, singleLine: Boolean = true,
                               options: KeyboardOptions = KeyboardOptions.Default, change: (String) -> Unit) {
    val ink = colorResource(R.color.ink)
    BasicTextField(value = value, onValueChange = change, singleLine = singleLine, maxLines = if (singleLine) 1 else 8,
        keyboardOptions = options,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp), cursorBrush = SolidColor(ink),
        decorationBox = { field -> Box { if (value.isEmpty()) Label(hint, muted = true); field() } })
}

private fun problemText(problem: Macros.Problem) = when (problem) {
    Macros.Problem.Blank -> R.string.macros_problem_blank
    Macros.Problem.TooLong -> R.string.macros_problem_too_long
    Macros.Problem.Duplicate -> R.string.macros_problem_duplicate
    Macros.Problem.Full -> R.string.macros_problem_full
}
