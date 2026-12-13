package org.theaterwit.stagemgrscan.scan

import org.junit.Assert.assertEquals
import org.junit.Test
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.EVENING_AT
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.EVENING_ID
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.MATINEE_AT
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.MATINEE_ID
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.doorList
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.otherCode
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.reservedTicket
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.ticketCode
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Contract: a ready ticket admits when `scanned_at` is within `admission_window_seconds`
 * of its own performance's start, before or after; more than that is wrong performance,
 * whose message ends with the ticket's performance date and time (`12/13/2026 at 7:30PM`).
 */
class OfflineJudgeWindowTest {
    private val window = 5400L
    private val list = doorList(reservedTicket(ticketCode), windowSeconds = window)

    private fun kindAt(scannedAt: Instant, doorList: OfflineDoorList = list, scanned: String = DocExamples.TICKET_URL) =
        OfflineJudge.judge(scanned, doorList, emptySet(), scannedAt).kind

    @Test
    fun `admits exactly at the window before curtain`() {
        assertEquals(VerdictKind.ADMITTED, kindAt(EVENING_AT.minusSeconds(window).toInstant()))
    }

    @Test
    fun `one second earlier than the window before curtain is wrong performance`() {
        assertEquals(VerdictKind.WRONG_PERFORMANCE, kindAt(EVENING_AT.minusSeconds(window + 1).toInstant()))
    }

    @Test
    fun `admits exactly at the window after curtain`() {
        assertEquals(VerdictKind.ADMITTED, kindAt(EVENING_AT.plusSeconds(window).toInstant()))
    }

    @Test
    fun `one second later than the window after curtain is wrong performance`() {
        assertEquals(VerdictKind.WRONG_PERFORMANCE, kindAt(EVENING_AT.plusSeconds(window + 1).toInstant()))
    }

    @Test
    fun `admits at curtain time`() {
        assertEquals(VerdictKind.ADMITTED, kindAt(EVENING_AT.toInstant()))
    }

    @Test
    fun `the window comes from the door list, not a fixed 90 minutes`() {
        val narrow = doorList(reservedTicket(ticketCode), windowSeconds = 600)
        assertEquals(VerdictKind.ADMITTED, kindAt(EVENING_AT.minusSeconds(600).toInstant(), narrow))
        assertEquals(VerdictKind.WRONG_PERFORMANCE, kindAt(EVENING_AT.minusSeconds(601).toInstant(), narrow))
    }

    @Test
    fun `a scan time in another zone is compared as the same instant`() {
        val utc = OffsetDateTime.parse("2026-12-13T01:30:00Z").plusSeconds(window).toInstant()
        assertEquals(VerdictKind.ADMITTED, kindAt(utc))
    }

    @Test
    fun `wrong performance message ends with the ticket's performance date and time`() {
        val verdict = OfflineJudge.judge(
            DocExamples.TICKET_URL, list, emptySet(), EVENING_AT.minusDays(1).toInstant(),
        )
        assertEquals(VerdictKind.WRONG_PERFORMANCE, verdict.kind)
        assertEquals(VerdictColour.YELLOW, verdict.colour)
        assertEquals("Ticket is for another performance: 12/12/2026 at 7:30PM", verdict.message)
    }

    @Test
    fun `a matinee ticket scanned at the evening show is wrong performance`() {
        val sameDay = doorList(
            reservedTicket(ticketCode, performanceId = MATINEE_ID, performanceAt = MATINEE_AT.toString()),
            reservedTicket(otherCode, performanceId = EVENING_ID, performanceAt = EVENING_AT.toString()),
        )
        val eveningDoors = EVENING_AT.minusMinutes(20).toInstant()

        val matinee = OfflineJudge.judge(DocExamples.TICKET_TOKEN, sameDay, emptySet(), eveningDoors)
        assertEquals(VerdictKind.WRONG_PERFORMANCE, matinee.kind)
        assertEquals("Ticket is for another performance: 12/12/2026 at 2:00PM", matinee.message)

        assertEquals(VerdictKind.ADMITTED, kindAt(eveningDoors, sameDay, DocExamples.OTHER_TICKET_TOKEN))
    }

    @Test
    fun `an evening ticket scanned at the matinee is wrong performance and the matinee ticket admits`() {
        val sameDay = doorList(
            reservedTicket(ticketCode, performanceId = MATINEE_ID, performanceAt = MATINEE_AT.toString()),
            reservedTicket(otherCode, performanceId = EVENING_ID, performanceAt = EVENING_AT.toString()),
        )
        val matineeDoors = MATINEE_AT.minusMinutes(20).toInstant()
        assertEquals(VerdictKind.ADMITTED, kindAt(matineeDoors, sameDay, DocExamples.TICKET_TOKEN))
        assertEquals(VerdictKind.WRONG_PERFORMANCE, kindAt(matineeDoors, sameDay, DocExamples.OTHER_TICKET_TOKEN))
    }

    @Test
    fun `a ready ticket whose performance time cannot be read is red send to box office`() {
        val unreadable = doorList(reservedTicket(ticketCode, performanceAt = "tonight"))
        assertEquals(VerdictKind.SEE_BOX_OFFICE, kindAt(EVENING_AT.toInstant(), unreadable))
    }
}
