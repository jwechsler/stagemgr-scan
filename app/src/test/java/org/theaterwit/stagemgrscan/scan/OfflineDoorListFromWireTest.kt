package org.theaterwit.stagemgrscan.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.theaterwit.stagemgrscan.api.ApiJson
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.api.DoorList
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.EVENING_AT
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.doorList
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.generalTicket
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.ticketCode
import java.time.Duration

/** Contract: `GET /door_list` as the offline judge stores it. */
class OfflineDoorListFromWireTest {
    @Test
    fun `the doc's door list example becomes one entry with its production and window`() {
        val list = OfflineDoorList.fromWire(ApiJson.decodeFromString(DoorList.serializer(), DocExamples.DOOR_LIST))
        assertEquals(Duration.ofSeconds(5400), list.admissionWindow)
        val entry = list.find("3b1f…e9a0")!!
        assertEquals(4821L, entry.orderId)
        assertEquals(912L, entry.performanceId)
        assertEquals("Sample Production", entry.production)
        assertEquals(EntryStatus.READY, entry.status)
        assertEquals(listOf("C-4", "C-5"), entry.seats)
    }

    @Test
    fun `an entry's production is joined from performances by performance id`() {
        val json = DocExamples.DOOR_LIST.replace("\"performance_id\": 912", "\"performance_id\": 999")
        val list = OfflineDoorList.fromWire(ApiJson.decodeFromString(DoorList.serializer(), json))
        assertNull(list.find("3b1f…e9a0")!!.production)

        val verdict = OfflineJudge.judge(
            DocExamples.TICKET_URL,
            doorList(DoorListFixtures.reservedTicket(ticketCode)),
            emptySet(),
            EVENING_AT.toInstant(),
        )
        assertEquals("Sample Production", verdict.production)
    }

    @Test
    fun `a general admission entry shows its ticket count`() {
        val two = OfflineJudge.judge(DocExamples.TICKET_URL, doorList(generalTicket(ticketCode, 2)), emptySet(), EVENING_AT.toInstant())
        assertEquals(VerdictKind.ADMITTED, two.kind)
        assertEquals("Sam Sample", two.holderName)
        assertEquals("2 tickets", two.seatsLine)

        val one = OfflineJudge.judge(DocExamples.TICKET_URL, doorList(generalTicket(ticketCode, 1)), emptySet(), EVENING_AT.toInstant())
        assertEquals("1 ticket", one.seatsLine)
    }

    @Test
    fun `a digest sent in upper case still matches the scanned token`() {
        val upper = DoorListFixtures.reservedTicket(ticketCode).replace(ticketCode.digest, ticketCode.digest.uppercase())
        val verdict = OfflineJudge.judge(DocExamples.TICKET_TOKEN, doorList(upper), emptySet(), EVENING_AT.toInstant())
        assertEquals(VerdictKind.ADMITTED, verdict.kind)
    }
}
