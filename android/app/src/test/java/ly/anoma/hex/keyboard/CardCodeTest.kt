package ly.anoma.hex.keyboard

import android.text.InputType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardCodeTest {
    private val text = InputType.TYPE_CLASS_TEXT
    private val web = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT

    @Test fun namesOfACardsSecurityCode() {
        for (name in listOf("CVV", "cvc2", "Security code", "Card code", "CSC", "Card verification number", "Enter CVV"))
            assertTrue(name, CardCode.asks(web, name, null))
        assertTrue(CardCode.asks(text, null, "Security Code"))
    }

    @Test fun otherFieldsAreNot() {
        for (name in listOf("Name on card", "Card number", "Postcode", "Discover", "Message", "Your access code word"))
            assertFalse(name, CardCode.asks(web, name, null))
        assertFalse(CardCode.asks(web, null, null))
        assertFalse(CardCode.asks(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, "CVV", null))
        assertFalse(CardCode.asks(InputType.TYPE_CLASS_NUMBER, "CVV", null))
    }

    @Test fun theLogNamesAFieldInOneShortLine() {
        assertEquals(" hint=\"Security code\" label=\"Pay\"", TypingLog.fieldNames("Security\n code", "Pay"))
        assertEquals("", TypingLog.fieldNames(null, ""))
        assertEquals(40, TypingLog.fieldNames("x".repeat(90), null).removePrefix(" hint=\"").removeSuffix("\"").length)
    }
}
