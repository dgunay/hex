package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmailAddressesTest {
    @Test fun whatCanBeSaved() {
        assertEquals(EmailAddresses.Problem.Blank, EmailAddresses.problem("", emptyList()))
        assertEquals(EmailAddresses.Problem.NotAnAddress, EmailAddresses.problem("sam", emptyList()))
        assertEquals(EmailAddresses.Problem.NotAnAddress, EmailAddresses.problem("sam @example.com", emptyList()))
        assertEquals(EmailAddresses.Problem.Duplicate, EmailAddresses.problem("Sam@Example.com", listOf("sam@example.com")))
        assertEquals(EmailAddresses.Problem.Full, EmailAddresses.problem("x@example.com", List(20) { "s$it@example.com" }))
        assertNull(EmailAddresses.problem("sam@example.com", emptyList()))
    }

    @Test fun theTokenIsTheAddressBeingTyped() {
        assertEquals("sa", EmailAddresses.token("pat@example.net, sa"))
        assertEquals("", EmailAddresses.token("pat@example.net; "))
        assertEquals(listOf("sam@example.com", "pat@example.net"), EmailAddresses.matches("", listOf("sam@example.com", "pat@example.net")))
        assertEquals(emptyList<String>(), EmailAddresses.matches("SAM@example.com", listOf("sam@example.com")))
    }

    @Test fun savedListRoundTrips() {
        val list = listOf("sam@example.com", "pat@example.net")
        assertEquals(list, EmailAddresses.decode(EmailAddresses.encode(list)))
        assertEquals(listOf("sam@example.com"), EmailAddresses.decode("sam@example.com\nnot an address\nSAM@example.com"))
    }
}
