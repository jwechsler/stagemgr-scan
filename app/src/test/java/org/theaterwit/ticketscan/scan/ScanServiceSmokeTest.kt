package org.theaterwit.ticketscan.scan

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.theaterwit.ticketscan.api.ApiResult
import org.theaterwit.ticketscan.api.DocExamples
import org.theaterwit.ticketscan.api.ScanOutcome
import org.theaterwit.ticketscan.fakes.FakeScannerClient
import org.theaterwit.ticketscan.fakes.InMemoryDoorListRepository
import org.theaterwit.ticketscan.fakes.InMemoryPairingStore
import org.theaterwit.ticketscan.fakes.InMemoryScanRepository
import org.theaterwit.ticketscan.fakes.RecordingScheduler
import org.theaterwit.ticketscan.pairing.StoredPairing
import org.theaterwit.ticketscan.store.DoorListMeta
import org.theaterwit.ticketscan.store.StoredDoorList
import org.theaterwit.ticketscan.store.UploadState
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/** Smoke checks of the scan flow; the full matrix lives in the tester's suite. */
class ScanServiceSmokeTest {
    private val zone = ZoneId.of("America/Chicago")
    private val clock = Clock.fixed(DoorListFixtures.EVENING_AT.minusMinutes(10).toInstant(), zone)
    private val client = FakeScannerClient()
    private val pairing = InMemoryPairingStore(StoredPairing(DocExamples.SERVER, DocExamples.DEVICE_TOKEN, 7, "Lobby phone 1"))
    private val doorLists = InMemoryDoorListRepository(
        StoredDoorList(
            DoorListMeta(LocalDate.of(2026, 12, 12), null, clock.instant()),
            DoorListFixtures.doorList(DoorListFixtures.reservedTicket(DoorListFixtures.ticketCode)),
        ),
    )
    private val scans = InMemoryScanRepository()
    private val scheduler = RecordingScheduler()
    private val service = ScanService(client, pairing, doorLists, scans, scheduler, clock) { DocExamples.CLIENT_SCAN_ID }

    @Test
    fun `unreachable server answers from the door list and queues the scan with its token`() = runTest {
        client.scanAnswer = ApiResult.Unreachable(IOException("offline"))

        val result = service.scan(DocExamples.TICKET_URL) as ScanFlowResult.Verdict

        assertEquals(VerdictKind.ADMITTED, result.verdict.kind)
        val stored = scans.all.single()
        assertEquals(UploadState.QUEUED, stored.uploadState)
        assertEquals(DocExamples.TICKET_TOKEN, stored.ticketToken)
        assertEquals(DocExamples.CLIENT_SCAN_ID, client.scansSent.single().clientScanId)
        assertEquals(1, scheduler.uploadRequests)
    }

    @Test
    fun `live admission is stored without token and marks the door list entry used`() = runTest {
        client.scanAnswer = ApiResult.Success(ScanOutcome(result = "admitted"))

        service.scan(DocExamples.TICKET_URL)

        val stored = scans.all.single()
        assertEquals(UploadState.NOT_NEEDED, stored.uploadState)
        assertNull(stored.ticketToken)
        assertEquals(EntryStatus.USED, doorLists.load()!!.find(DoorListFixtures.ticketCode.digest)!!.status)
    }

    @Test
    fun `unauthorized clears the pairing and stores nothing`() = runTest {
        client.scanAnswer = ApiResult.Unauthorized("revoked")

        assertEquals(ScanFlowResult.Unpaired, service.scan(DocExamples.TICKET_URL))
        assertNull(pairing.current())
        assertEquals(0, scans.all.size)
    }
}
