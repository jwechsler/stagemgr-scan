package org.theaterwit.stagemgrscan.scan

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.theaterwit.stagemgrscan.api.ApiJson
import org.theaterwit.stagemgrscan.api.ApiResult
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.api.DoorList
import org.theaterwit.stagemgrscan.api.StatusResponse
import org.theaterwit.stagemgrscan.fakes.FakeScannerClient
import org.theaterwit.stagemgrscan.fakes.InMemoryDoorListRepository
import org.theaterwit.stagemgrscan.fakes.InMemoryPairingStore
import org.theaterwit.stagemgrscan.fakes.InMemoryScanRepository
import org.theaterwit.stagemgrscan.pairing.StoredPairing
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.doorList
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.doorListJson
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.reservedTicket
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.ticketCode
import org.theaterwit.stagemgrscan.store.DataRetention
import org.theaterwit.stagemgrscan.store.DoorListMeta
import org.theaterwit.stagemgrscan.store.StoredDoorList
import org.theaterwit.stagemgrscan.store.db.EntityMappers
import org.theaterwit.stagemgrscan.sync.DoorListSync
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * Contract: a development server's `GET /door_list` carries a top-level `pretend_time`
 * (ISO 8601 with offset), absent otherwise; `GET /status` carries it or null.
 */
class PretendTimeDoorListTest {
    private val pretend = "2027-02-17T13:00:00-06:00"
    private val pretendAt: OffsetDateTime = OffsetDateTime.parse(pretend)
    private val zone = ZoneId.of("America/Chicago")

    private fun decode(json: String): DoorList = ApiJson.decodeFromString(DoorList.serializer(), json)

    private fun stored(list: OfflineDoorList) =
        StoredDoorList(DoorListMeta(LocalDate.of(2026, 12, 12), null, Instant.EPOCH), list)

    @Test
    fun `door list JSON with pretend_time decodes it as the offline list's pretend time`() {
        val wire = decode(doorListJson(reservedTicket(ticketCode), pretendTime = pretend))

        assertEquals(pretend, wire.pretendTime)
        assertEquals(pretendAt, OfflineDoorList.fromWire(wire).pretendTime)
    }

    @Test
    fun `door list JSON without pretend_time has none`() {
        val wire = decode(doorListJson(reservedTicket(ticketCode)))

        assertNull(wire.pretendTime)
        assertNull(OfflineDoorList.fromWire(wire).pretendTime)
    }

    @Test
    fun `an unreadable pretend_time is treated as absent`() {
        assertNull(doorList(reservedTicket(ticketCode), pretendTime = "tomorrow").pretendTime)
    }

    @Test
    fun `status JSON carries pretend_time or null`() {
        val withPretend = DocExamples.STATUS.replace("\"api_version\": 1", "\"api_version\": 1, \"pretend_time\": \"$pretend\"")
        val withNull = DocExamples.STATUS.replace("\"api_version\": 1", "\"api_version\": 1, \"pretend_time\": null")

        assertEquals(pretend, ApiJson.decodeFromString(StatusResponse.serializer(), withPretend).pretendTime)
        assertNull(ApiJson.decodeFromString(StatusResponse.serializer(), withNull).pretendTime)
        assertNull(ApiJson.decodeFromString(StatusResponse.serializer(), DocExamples.STATUS).pretendTime)
    }

    @Test
    fun `a pretend time round-trips through the repository and its flow`() = runTest {
        val repository = InMemoryDoorListRepository()

        repository.replace(stored(doorList(reservedTicket(ticketCode), pretendTime = pretend)))

        assertEquals(pretendAt, repository.load()!!.pretendTime)
        assertEquals(pretendAt, repository.pretendTime.first())
    }

    @Test
    fun `a list without pretend time replaces one with it and clears it`() = runTest {
        val repository = InMemoryDoorListRepository(stored(doorList(reservedTicket(ticketCode), pretendTime = pretend)))

        repository.replace(stored(doorList(reservedTicket(ticketCode))))

        assertNull(repository.load()!!.pretendTime)
        assertNull(repository.pretendTime.first())
    }

    @Test
    fun `a synced door list with pretend_time is stored with it`() = runTest {
        val client = FakeScannerClient()
        val repository = InMemoryDoorListRepository()
        val pairing = InMemoryPairingStore(StoredPairing(DocExamples.SERVER, DocExamples.DEVICE_TOKEN, 7, "Lobby phone 1"))
        val clock = Clock.fixed(Instant.parse("2026-12-12T20:00:00Z"), zone)
        val sync = DoorListSync(client, pairing, repository, DataRetention(repository, InMemoryScanRepository(), zone), clock)
        client.doorListAnswer = ApiResult.Success(decode(doorListJson(reservedTicket(ticketCode), pretendTime = pretend)))

        sync.sync()

        assertEquals(pretendAt, repository.load()!!.pretendTime)
    }

    @Test
    fun `the Room row mapping keeps the pretend time and its offset, and keeps null as null`() {
        val withPretend = stored(doorList(reservedTicket(ticketCode), pretendTime = pretend))
        val row = EntityMappers.metaEntity(withPretend)
        assertEquals(pretend, row.pretendTime)
        assertEquals(pretendAt, EntityMappers.offlineDoorList(row, emptyList()).pretendTime)

        val plainRow = EntityMappers.metaEntity(stored(doorList(reservedTicket(ticketCode))))
        assertNull(plainRow.pretendTime)
        assertNull(EntityMappers.offlineDoorList(plainRow, emptyList()).pretendTime)
    }
}
