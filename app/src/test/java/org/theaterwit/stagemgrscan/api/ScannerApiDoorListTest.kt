package org.theaterwit.stagemgrscan.api

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.theaterwit.stagemgrscan.api.MockServerFixture.MOUNT
import org.theaterwit.stagemgrscan.api.MockServerFixture.respond

/** Contract: the `GET /door_list` example decodes field for field. */
class ScannerApiDoorListTest {
    private val server = MockWebServer()

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    @Test
    fun `the doc's door list example decodes`() = runTest {
        respond(server, 200, DocExamples.DOOR_LIST)

        val list = (MockServerFixture.api(this, server.url(MOUNT).toString()).doorList() as ApiResult.Success).value

        assertEquals("2026-12-12T17:00:00-06:00", list.generatedAt)
        assertEquals("2026-12-12", list.date)
        assertEquals(5400L, list.admissionWindowSeconds)
        assertEquals(
            DoorListPerformance(
                id = 912,
                production = "Sample Production",
                performanceAt = "2026-12-12T19:30:00-06:00",
                venue = "Main Stage",
                counts = PerformanceCounts(digitalOrders = 41, admitted = 3),
            ),
            list.performances.single(),
        )
        val ticket = list.tickets.single()
        assertEquals("3b1f…e9a0", ticket.tokenDigest)
        assertEquals(4821L, ticket.orderId)
        assertEquals(912L, ticket.performanceId)
        assertEquals("2026-12-12T19:30:00-06:00", ticket.performanceAt)
        assertEquals("Pat Example", ticket.holderName)
        assertEquals(Seating.RESERVED, ticket.seating)
        assertEquals(listOf("C-4", "C-5"), ticket.seats)
        assertNull(ticket.ticketCount)
        assertEquals(DoorListStatus.READY, ticket.status)
    }

    @Test
    fun `a general admission entry decodes its ticket count in place of seats`() {
        val json = DocExamples.DOOR_LIST
            .replace("\"seating\": \"reserved\"", "\"seating\": \"general\"")
            .replace("\"seats\": [\"C-4\", \"C-5\"]", "\"ticket_count\": 3")

        val ticket = ApiJson.decodeFromString(DoorList.serializer(), json).tickets.single()

        assertEquals(3, ticket.ticketCount)
        assertNull(ticket.seats)
    }

    @Test
    fun `a day with no performances decodes to empty lists`() {
        val json = """{"generated_at":"2026-12-14T17:00:00-06:00","date":"2026-12-14","admission_window_seconds":5400,"performances":[],"tickets":[]}"""

        val list = ApiJson.decodeFromString(DoorList.serializer(), json)

        assertEquals(emptyList<DoorListPerformance>(), list.performances)
        assertEquals(emptyList<DoorListTicket>(), list.tickets)
    }
}
