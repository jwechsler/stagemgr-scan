package org.theaterwit.stagemgrscan.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.theaterwit.stagemgrscan.api.ApiJson
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.api.ScanOutcome
import java.time.OffsetDateTime

/** Contract: the `POST /scans` outcome bodies and their `result` values, through the app's Json. */
class OutcomeMapperTest {
    private fun verdictOf(body: String, isOffline: Boolean = false): ScanVerdict =
        OutcomeMapper.toVerdict(ApiJson.decodeFromString(ScanOutcome.serializer(), body), isOffline)

    @Test
    fun `admitted reserved example is green with the seat labels`() {
        val verdict = verdictOf(DocExamples.ADMITTED_RESERVED)
        assertEquals(VerdictKind.ADMITTED, verdict.kind)
        assertEquals(VerdictColour.GREEN, verdict.colour)
        assertEquals("Admitted", verdict.message)
        assertEquals("Pat Example", verdict.holderName)
        assertEquals("C-4, C-5", verdict.seatsLine)
        assertEquals("Sample Production", verdict.production)
        assertEquals(OffsetDateTime.parse("2026-12-12T19:30:00-06:00"), verdict.performanceAt)
        assertNull(verdict.firstAdmitted)
        assertFalse(verdict.isOffline)
    }

    @Test
    fun `wrong performance general admission example is yellow with the ticket count and the server's message`() {
        val verdict = verdictOf(DocExamples.WRONG_PERFORMANCE_GENERAL)
        assertEquals(VerdictKind.WRONG_PERFORMANCE, verdict.kind)
        assertEquals(VerdictColour.YELLOW, verdict.colour)
        assertEquals("Ticket is for another performance: 12/13/2026 at 7:30PM", verdict.message)
        assertEquals("Sam Sample", verdict.holderName)
        assertEquals("2 tickets", verdict.seatsLine)
        assertEquals(OffsetDateTime.parse("2026-12-13T19:30:00-06:00"), verdict.performanceAt)
    }

    @Test
    fun `general admission with one ticket says 1 ticket`() {
        val verdict = verdictOf(DocExamples.WRONG_PERFORMANCE_GENERAL.replace("\"ticket_count\": 2", "\"ticket_count\": 1"))
        assertEquals("1 ticket", verdict.seatsLine)
    }

    @Test
    fun `already admitted example is yellow and carries when, how and by which device`() {
        val verdict = verdictOf(DocExamples.ALREADY_ADMITTED)
        assertEquals(VerdictKind.ALREADY_ADMITTED, verdict.kind)
        assertEquals(VerdictColour.YELLOW, verdict.colour)
        assertEquals("Already admitted", verdict.message)
        assertEquals("C-4, C-5", verdict.seatsLine)
        val first = verdict.firstAdmitted
        assertNotNull(first)
        assertEquals(OffsetDateTime.parse("2026-12-12T19:12:05-06:00"), first!!.at)
        assertEquals("digital", first.via)
        assertEquals("Lobby phone 1", first.by)
    }

    @Test
    fun `already admitted on paper has no admitting device`() {
        val body = DocExamples.ALREADY_ADMITTED
            .replace("\"first_admitted_via\": \"digital\"", "\"first_admitted_via\": \"paper\"")
            .replace("\"first_admitted_by\": \"Lobby phone 1\"", "\"first_admitted_by\": null")
        val first = verdictOf(body).firstAdmitted!!
        assertEquals("paper", first.via)
        assertNull(first.by)
        assertNotNull(first.at)
    }

    @Test
    fun `already admitted before fulfillment times were recorded has no first admission time`() {
        val body = DocExamples.ALREADY_ADMITTED
            .replace("\"first_admitted_at\": \"2026-12-12T19:12:05-06:00\"", "\"first_admitted_at\": null")
            .replace("\"first_admitted_via\": \"digital\"", "\"first_admitted_via\": \"paper\"")
            .replace("\"first_admitted_by\": \"Lobby phone 1\"", "\"first_admitted_by\": null")
        val verdict = verdictOf(body)
        assertEquals(VerdictKind.ALREADY_ADMITTED, verdict.kind)
        val first = verdict.firstAdmitted!!
        assertNull(first.at)
        assertEquals("paper", first.via)
    }

    @Test
    fun `already admitted with every first-admitted field null is still yellow already admitted`() {
        val body = DocExamples.ALREADY_ADMITTED
            .replace("\"first_admitted_at\": \"2026-12-12T19:12:05-06:00\"", "\"first_admitted_at\": null")
            .replace("\"first_admitted_via\": \"digital\"", "\"first_admitted_via\": null")
            .replace("\"first_admitted_by\": \"Lobby phone 1\"", "\"first_admitted_by\": null")
        val verdict = verdictOf(body)
        assertEquals(VerdictKind.ALREADY_ADMITTED, verdict.kind)
        assertNull(verdict.firstAdmitted?.at)
        assertNull(verdict.firstAdmitted?.via)
        assertNull(verdict.firstAdmitted?.by)
    }

    @Test
    fun `see box office is red`() {
        // The doc gives no see_box_office body; it is the reserved body with that result.
        val body = DocExamples.ADMITTED_RESERVED
            .replace("\"result\": \"admitted\"", "\"result\": \"see_box_office\"")
            .replace("\"message\": \"Admitted\"", "\"message\": \"Send to box office\"")
        val verdict = verdictOf(body)
        assertEquals(VerdictKind.SEE_BOX_OFFICE, verdict.kind)
        assertEquals(VerdictColour.RED, verdict.colour)
        assertEquals("Send to box office", verdict.message)
        assertEquals("Pat Example", verdict.holderName)
    }

    @Test
    fun `the bare not valid body is red with no order details`() {
        val verdict = verdictOf(DocExamples.NOT_VALID)
        assertEquals(VerdictKind.NOT_VALID, verdict.kind)
        assertEquals(VerdictColour.RED, verdict.colour)
        assertEquals("Not a valid ticket", verdict.message)
        assertNull(verdict.holderName)
        assertNull(verdict.seatsLine)
        assertNull(verdict.production)
        assertNull(verdict.performanceAt)
        assertNull(verdict.firstAdmitted)
    }

    @Test
    fun `a result this app does not know is red send to box office with the server's message`() {
        val verdict = verdictOf("""{ "result": "quarantined", "message": "Ask the house manager", "order_id": 4821 }""")
        assertEquals(VerdictKind.SEE_BOX_OFFICE, verdict.kind)
        assertEquals(VerdictColour.RED, verdict.colour)
        assertEquals("Ask the house manager", verdict.message)
    }

    @Test
    fun `a missing or blank message falls back to the app's wording for the result`() {
        assertEquals(ScanStrings.MESSAGE_ADMITTED, verdictOf("""{ "result": "admitted" }""").message)
        assertEquals(ScanStrings.MESSAGE_NOT_VALID, verdictOf("""{ "result": "not_valid", "message": "" }""").message)
    }

    @Test
    fun `unknown JSON keys in an outcome are ignored`() {
        val body = DocExamples.ADMITTED_RESERVED.replace(
            "\"result\": \"admitted\",",
            "\"result\": \"admitted\", \"brand_new\": {\"nested\": [1, 2]}, \"flag\": true,",
        )
        val verdict = verdictOf(body)
        assertEquals(VerdictKind.ADMITTED, verdict.kind)
        assertEquals("C-4, C-5", verdict.seatsLine)
    }

    @Test
    fun `the offline flag is carried for an uploaded offline scan`() {
        assertTrue(verdictOf(DocExamples.ADMITTED_RESERVED, isOffline = true).isOffline)
    }

    @Test
    fun `headlines are the app's own words per result`() {
        assertEquals(ScanStrings.HEADLINE_ADMITTED, verdictOf(DocExamples.ADMITTED_RESERVED).headline)
        assertEquals(ScanStrings.HEADLINE_WRONG_PERFORMANCE, verdictOf(DocExamples.WRONG_PERFORMANCE_GENERAL).headline)
        assertEquals(ScanStrings.HEADLINE_ALREADY_ADMITTED, verdictOf(DocExamples.ALREADY_ADMITTED).headline)
        assertEquals(ScanStrings.HEADLINE_NOT_VALID, verdictOf(DocExamples.NOT_VALID).headline)
    }
}
