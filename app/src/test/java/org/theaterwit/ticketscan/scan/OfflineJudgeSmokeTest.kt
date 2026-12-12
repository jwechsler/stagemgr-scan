package org.theaterwit.ticketscan.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.OffsetDateTime

class OfflineJudgeSmokeTest {
    private val token = "EXAMPLEticketTOKENnotREAL0000000"
    private val performanceAt = OffsetDateTime.parse("2026-12-12T19:30:00-06:00")

    private fun listWith(status: EntryStatus) = OfflineDoorList(
        entries = listOf(
            DoorListEntry(
                tokenDigest = TicketCode.parse(token)!!.digest,
                orderId = 4821,
                performanceId = 912,
                performanceAt = performanceAt,
                holderName = "Pat Example",
                seating = "reserved",
                seats = listOf("C-4", "C-5"),
                ticketCount = null,
                status = status,
                production = "Sample Production",
            ),
        ),
        admissionWindow = Duration.ofSeconds(5400),
    )

    @Test
    fun `admits a ready ticket scanned from its URL within the window`() {
        val verdict = OfflineJudge.judge(
            "https://tickets.example.org/tickets/t/$token",
            listWith(EntryStatus.READY),
            emptySet(),
            performanceAt.minusMinutes(18).toInstant(),
        )
        assertEquals(VerdictKind.ADMITTED, verdict.kind)
        assertEquals("C-4, C-5", verdict.seatsLine)
        assertTrue(verdict.isOffline)
    }

    @Test
    fun `text that is not a ticket code is red and never looked up`() {
        val verdict = OfflineJudge.judge("hello", null, emptySet(), performanceAt.toInstant())
        assertEquals(VerdictKind.NOT_VALID, verdict.kind)
        assertNull(TicketCode.parse("https://example.org/t/short"))
    }
}
