package org.theaterwit.stagemgrscan.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.theaterwit.stagemgrscan.api.DocExamples

/** Contract: a ticket token is `[A-Za-z0-9_-]{32}`, scanned as `<mount>/t/<token>` or bare. */
class TicketCodeParseTest {
    private val token = DocExamples.TICKET_TOKEN

    private fun tokenOf(text: String): String? = TicketCode.parse(text)?.token

    @Test
    fun `reads the token from the ticket URL under the tickets mount path`() {
        assertEquals(token, tokenOf(DocExamples.TICKET_URL))
    }

    @Test
    fun `reads the token from a ticket URL with no mount path`() {
        assertEquals(token, tokenOf("https://tickets.example.org/t/$token"))
    }

    @Test
    fun `accepts the bare 32-character token`() {
        assertEquals(token, tokenOf(token))
    }

    @Test
    fun `accepts every URL-safe character in a bare token`() {
        val urlSafe = "abc_DEF-0123456789abcdefghijklmn"
        assertEquals(urlSafe, tokenOf(urlSafe))
    }

    @Test
    fun `accepts a ticket URL with a trailing slash`() {
        assertEquals(token, tokenOf("${DocExamples.TICKET_URL}/"))
    }

    @Test
    fun `ignores surrounding whitespace on a URL and on a bare token`() {
        assertEquals(token, tokenOf("  ${DocExamples.TICKET_URL}\n"))
        assertEquals(token, tokenOf("\t$token  "))
    }

    @Test
    fun `rejects a 31-character token bare and in a URL`() {
        val short = token.dropLast(1)
        assertNull(tokenOf(short))
        assertNull(tokenOf("https://tickets.example.org/tickets/t/$short"))
    }

    @Test
    fun `rejects a 33-character token bare and in a URL`() {
        val long = token + "0"
        assertNull(tokenOf(long))
        assertNull(tokenOf("https://tickets.example.org/tickets/t/$long"))
    }

    @Test
    fun `rejects a token with a character outside the URL-safe set`() {
        assertNull(tokenOf(token.dropLast(1) + "+"))
        assertNull(tokenOf(token.dropLast(1) + "="))
    }

    @Test
    fun `rejects URLs that are not a ticket page`() {
        assertNull(tokenOf("https://tickets.example.org/tickets/"))
        assertNull(tokenOf("https://tickets.example.org/tickets/orders/4821"))
        assertNull(tokenOf("https://tickets.example.org/tickets/x/$token"))
        assertNull(tokenOf("https://tickets.example.org/tickets/t/$token/extra"))
        assertNull(tokenOf(DocExamples.SERVER))
    }

    @Test
    fun `rejects arbitrary text and an empty scan`() {
        assertNull(tokenOf("hello"))
        assertNull(tokenOf(""))
        assertNull(tokenOf("   "))
        assertNull(tokenOf(DocExamples.PAIRING_QR))
    }

    @Test
    fun `the URL form and the bare form of one token are the same code`() {
        val fromUrl = TicketCode.parse(DocExamples.TICKET_URL)
        assertNotNull(fromUrl)
        assertEquals(TicketCode.parse(token), fromUrl)
        assertEquals(TicketCode.parse(token).hashCode(), fromUrl.hashCode())
    }
}
