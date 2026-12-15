package org.theaterwit.stagemgrscan.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.theaterwit.stagemgrscan.scan.OutcomeMapper
import org.theaterwit.stagemgrscan.scan.VerdictKind

/** Contract: the device's venue in the pairing, status and door list answers, present or not. */
class DeviceVenueParsingTest {
    private fun pairing(json: String) = ApiJson.decodeFromString(PairingResponse.serializer(), json)

    private fun status(json: String) = ApiJson.decodeFromString(StatusResponse.serializer(), json)

    private fun doorList(json: String) = ApiJson.decodeFromString(DoorList.serializer(), json)

    @Test
    fun `pairing answer carries the venue of an assigned device`() {
        assertEquals(DeviceInfo(7, "Lobby phone 1", "Studio Two"), pairing(DocExamples.PAIRING_CREATED_FOR_VENUE).device)
    }

    @Test
    fun `pairing answer without the venue key reads as no venue`() {
        assertNull(pairing(DocExamples.PAIRING_CREATED).device.venue)
    }

    @Test
    fun `status answer carries the venue of an assigned device`() {
        assertEquals("Studio Two", status(DocExamples.STATUS_FOR_VENUE).device.venue)
    }

    @Test
    fun `status answer with a null venue or without the key reads as no venue`() {
        assertNull(status(DocExamples.STATUS_ALL_VENUES).device.venue)
        assertNull(status(DocExamples.STATUS).device.venue)
    }

    @Test
    fun `door list names the venue of an assigned device`() {
        val list = doorList(DocExamples.DOOR_LIST_FOR_VENUE)

        assertEquals("Studio Two", list.venue)
        assertEquals("Studio Two", list.performances.single().venue)
        assertEquals(2, list.tickets.single().ticketCount)
    }

    @Test
    fun `door list without the venue key reads as no venue`() {
        assertNull(doorList(DocExamples.DOOR_LIST).venue)
    }

    @Test
    fun `a ticket for another venue is the existing wrong performance result with the server's message`() {
        val outcome = ApiJson.decodeFromString(ScanOutcome.serializer(), DocExamples.WRONG_PERFORMANCE_OTHER_VENUE)

        val verdict = OutcomeMapper.toVerdict(outcome)

        assertEquals(VerdictKind.WRONG_PERFORMANCE, verdict.kind)
        assertEquals("Ticket is for another venue: Studio Two, 12/13/2026 at 7:30PM", verdict.message)
    }
}
