package org.theaterwit.stagemgrscan.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.theaterwit.stagemgrscan.api.DocExamples

/** Contract: `token_digest` is the lowercase hex SHA-256 of the ticket token. */
class TicketCodeDigestTest {
    // Computed outside the app: printf '%s' <token> | shasum -a 256
    private val ticketDigest = "4bcec497772b4aa707bd3017cbf75a0a0b00e33da9bd6734f9fe66495ced6ec8"
    private val otherDigest = "88aba012294dceffe7706914d19962de85780247ac59639e79ba1a36b2f9521b"

    @Test
    fun `digest is the lowercase hex SHA-256 of the bare token`() {
        assertEquals(ticketDigest, TicketCode.parse(DocExamples.TICKET_TOKEN)!!.digest)
        assertEquals(otherDigest, TicketCode.parse(DocExamples.OTHER_TICKET_TOKEN)!!.digest)
    }

    @Test
    fun `digest of a scanned URL is the digest of its token, not of the URL`() {
        assertEquals(ticketDigest, TicketCode.parse(DocExamples.TICKET_URL)!!.digest)
    }

    @Test
    fun `toString never shows the token`() {
        val fromUrl = TicketCode.parse(DocExamples.TICKET_URL)!!
        val bare = TicketCode.parse(DocExamples.TICKET_TOKEN)!!
        assertFalse(fromUrl.toString().contains(DocExamples.TICKET_TOKEN))
        assertFalse(bare.toString().contains(DocExamples.TICKET_TOKEN))
        assertFalse("$bare".contains(DocExamples.TICKET_TOKEN))
    }
}
