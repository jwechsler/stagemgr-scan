package org.theaterwit.stagemgrscan.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.EVENING_AT
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.doorList
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.otherCode
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.reservedTicket
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.ticketCode
import java.time.Instant

/**
 * Contract: door list `status` is `ready`, `used`, `see_box_office` or `not_valid`, with
 * the same meanings as the scan outcomes. Every offline verdict is marked offline.
 */
class OfflineJudgeStatusTest {
    private val inWindow: Instant = EVENING_AT.minusMinutes(18).toInstant()

    private fun judge(status: String, scannedHere: Set<String> = emptySet()): ScanVerdict =
        OfflineJudge.judge(DocExamples.TICKET_URL, doorList(reservedTicket(ticketCode, status)), scannedHere, inWindow)

    @Test
    fun `ready within the window is green admitted with the entry's details`() {
        val verdict = judge("ready")
        assertEquals(VerdictKind.ADMITTED, verdict.kind)
        assertEquals(VerdictColour.GREEN, verdict.colour)
        assertEquals("Pat Example", verdict.holderName)
        assertEquals("C-4, C-5", verdict.seatsLine)
        assertEquals(EVENING_AT, verdict.performanceAt)
        assertTrue(verdict.isOffline)
    }

    @Test
    fun `used is yellow already admitted`() {
        val verdict = judge("used")
        assertEquals(VerdictKind.ALREADY_ADMITTED, verdict.kind)
        assertEquals(VerdictColour.YELLOW, verdict.colour)
        assertTrue(verdict.isOffline)
    }

    @Test
    fun `see box office is red`() {
        val verdict = judge("see_box_office")
        assertEquals(VerdictKind.SEE_BOX_OFFICE, verdict.kind)
        assertEquals(VerdictColour.RED, verdict.colour)
        assertTrue(verdict.isOffline)
    }

    @Test
    fun `not valid is red`() {
        val verdict = judge("not_valid")
        assertEquals(VerdictKind.NOT_VALID, verdict.kind)
        assertEquals(VerdictColour.RED, verdict.colour)
        assertTrue(verdict.isOffline)
    }

    @Test
    fun `a status from a newer server is red send to box office, never admitted`() {
        assertEquals(VerdictKind.SEE_BOX_OFFICE, judge("quarantined").kind)
    }

    @Test
    fun `a ready ticket already admitted on this phone is yellow already admitted`() {
        val verdict = judge("ready", scannedHere = setOf(ticketCode.digest))
        assertEquals(VerdictKind.ALREADY_ADMITTED, verdict.kind)
        assertEquals(ScanStrings.MESSAGE_ALREADY_SCANNED_HERE, verdict.message)
        assertTrue(verdict.isOffline)
    }

    @Test
    fun `another ticket admitted on this phone does not block this one`() {
        assertEquals(VerdictKind.ADMITTED, judge("ready", scannedHere = setOf(otherCode.digest)).kind)
    }

    @Test
    fun `a ticket code that is not on the list is red not valid`() {
        val verdict = OfflineJudge.judge(
            DocExamples.OTHER_TICKET_TOKEN, doorList(reservedTicket(ticketCode)), emptySet(), inWindow,
        )
        assertEquals(VerdictKind.NOT_VALID, verdict.kind)
        assertEquals(ScanStrings.MESSAGE_NOT_ON_LIST, verdict.message)
        assertNull(verdict.holderName)
        assertTrue(verdict.isOffline)
    }

    @Test
    fun `with no door list a ticket code is red send to box office`() {
        val verdict = OfflineJudge.judge(DocExamples.TICKET_URL, null, emptySet(), inWindow)
        assertEquals(VerdictKind.SEE_BOX_OFFICE, verdict.kind)
        assertEquals(ScanStrings.MESSAGE_NO_DOOR_LIST, verdict.message)
        assertTrue(verdict.isOffline)
    }

    @Test
    fun `text that is not a ticket code is red without a lookup, list or no list`() {
        val withList = OfflineJudge.judge("hello", doorList(reservedTicket(ticketCode)), emptySet(), inWindow)
        val withoutList = OfflineJudge.judge("hello", null, emptySet(), inWindow)
        for (verdict in listOf(withList, withoutList)) {
            assertEquals(VerdictKind.NOT_VALID, verdict.kind)
            assertEquals(ScanStrings.MESSAGE_NOT_A_TICKET_CODE, verdict.message)
            assertTrue(verdict.isOffline)
        }
    }

    @Test
    fun `the bare token finds the same entry as the ticket URL`() {
        val verdict = OfflineJudge.judge(DocExamples.TICKET_TOKEN, doorList(reservedTicket(ticketCode)), emptySet(), inWindow)
        assertEquals(VerdictKind.ADMITTED, verdict.kind)
    }
}
