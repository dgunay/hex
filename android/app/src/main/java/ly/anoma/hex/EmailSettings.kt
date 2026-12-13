package ly.anoma.hex

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ly.anoma.hex.keyboard.EmailAddresses
import ly.anoma.hex.typing.TypingPreferences

/** Labs › Keyboard › Your email addresses' list: a field to add one, and the saved ones below in the order the strip
 * offers them, each with Remove. */
@Composable
internal fun EmailAddressesPage(typing: TypingPreferences, revision: Int) {
    val list = remember(revision) { typing.emailAddresses }
    var address by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<EmailAddresses.Problem?>(null) }
    fun add() {
        val cleaned = EmailAddresses.cleaned(address)
        problem = EmailAddresses.problem(cleaned, list)
        if (problem == null) { typing.emailAddresses = list + cleaned; address = "" }
    }
    Label(stringResource(R.string.email_addresses_intro), muted = true, size = 14, lines = Int.MAX_VALUE)
    Card {
        Field(address, stringResource(R.string.email_addresses_hint), options = KeyboardOptions(
            capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Done)) { address = it; problem = null }
        Rule()
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Label(problem?.let { stringResource(problemText(it)) } ?: "", muted = true, size = 13, lines = 3, mod = Modifier.weight(1f))
            Action(stringResource(R.string.macros_add)) { add() }
        }
    }
    if (list.isNotEmpty()) Card {
        list.forEachIndexed { index, saved ->
            if (index != 0) Rule()
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Label(saved, lines = 2, mod = Modifier.weight(1f))
                Action(stringResource(R.string.macros_remove)) { typing.emailAddresses = EmailAddresses.removed(list, index) }
            }
        }
    }
}

private fun problemText(problem: EmailAddresses.Problem) = when (problem) {
    EmailAddresses.Problem.Blank -> R.string.email_addresses_problem_blank
    EmailAddresses.Problem.NotAnAddress -> R.string.email_addresses_problem_invalid
    EmailAddresses.Problem.Duplicate -> R.string.email_addresses_problem_duplicate
    EmailAddresses.Problem.Full -> R.string.email_addresses_problem_full
}
