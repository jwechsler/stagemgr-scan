package org.theaterwit.stagemgrscan.scan

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.theaterwit.stagemgrscan.api.ApiResult
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.api.ScanOutcome
import org.theaterwit.stagemgrscan.fakes.FakeScannerClient
import org.theaterwit.stagemgrscan.fakes.InMemoryDoorListRepository
import org.theaterwit.stagemgrscan.fakes.InMemoryPairingStore
import org.theaterwit.stagemgrscan.fakes.InMemoryScanRepository
import org.theaterwit.stagemgrscan.fakes.MutableClock
import org.theaterwit.stagemgrscan.fakes.RecordingScheduler
import org.theaterwit.stagemgrscan.pairing.StoredPairing
import org.theaterwit.stagemgrscan.store.DoorListMeta
import org.theaterwit.stagemgrscan.store.StoredDoorList
import org.theaterwit.stagemgrscan.store.UploadState
import java.io.IOException
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

class ScanServiceTest {
    private val zone = ZoneId.of("America/Chicago")
    private val clock = MutableClock(DoorListFixtures.EVENING_AT.minusMinutes(10).toInstant(), zone)
    private val client = FakeScannerClient()
    private val pairing = InMemoryPairingStore(StoredPairing(DocExamples.SERVER, DocExamples.DEVICE_TOKEN, 7, "Lobby phone 1"))
    private val doorLists = InMemoryDoorListRepository(
        StoredDoorList(
            DoorListMeta(LocalDate.of(2026, 12, 12), null, clock.instant()),
            DoorListFixtures.doorList(
                DoorListFixtures.reservedTicket(DoorListFixtures.ticketCode),
                DoorListFixtures.reservedTicket(DoorListFixtures.otherCode),
            ),
        ),
    )
    private val scans = InMemoryScanRepository()
    private val scheduler = RecordingScheduler()
    private var online = true
    private var idsIssued = 0
    private val service = ScanService(client, pairing, doorLists, scans, scheduler, clock, isOnline = { online }) {
        idsIssued++
        "scan-$idsIssued"
    }

    private suspend fun entryStatus(code: TicketCode) = doorLists.load()!!.find(code.digest)!!.status

    private suspend fun verdictOf(text: String = DocExamples.TICKET_URL) = (service.scan(text) as ScanFlowResult.Verdict).verdict

    // --- Not a ticket code ---

    @Test
    fun `text that is not a ticket code is red, stores nothing and makes no network call`() = runTest {
        val verdict = verdictOf("https://example.org/some/other/page")

        assertEquals(VerdictColour.RED, verdict.colour)
        assertEquals(ScanStrings.MESSAGE_NOT_A_TICKET_CODE, verdict.message)
        assertTrue(scans.all.isEmpty())
        assertTrue(client.scansSent.isEmpty())
        assertEquals(0, scheduler.uploadRequests)
    }

    // --- Live answers ---

    @Test
    fun `live admission is stored as not needing upload without the token and marks the entry used`() = runTest {
        client.scanAnswer = ApiResult.Success(ScanOutcome(result = "admitted"))

        val verdict = verdictOf()

        assertEquals(VerdictKind.ADMITTED, verdict.kind)
        val stored = scans.all.single()
        assertEquals(UploadState.NOT_NEEDED, stored.uploadState)
        assertNull(stored.ticketToken)
        assertEquals(EntryStatus.USED, entryStatus(DoorListFixtures.ticketCode))
        assertEquals(EntryStatus.READY, entryStatus(DoorListFixtures.otherCode))
        assertEquals(0, scheduler.uploadRequests)
    }

    @Test
    fun `live already admitted also marks the door list entry used`() = runTest {
        client.scanAnswer = ApiResult.Success(ScanOutcome(result = "already_admitted"))

        assertEquals(VerdictColour.YELLOW, verdictOf().colour)
        assertEquals(EntryStatus.USED, entryStatus(DoorListFixtures.ticketCode))
        assertNull(scans.all.single().ticketToken)
    }

    @Test
    fun `live wrong performance does not mark the door list entry used`() = runTest {
        client.scanAnswer = ApiResult.Success(ScanOutcome(result = "wrong_performance"))

        assertEquals(VerdictKind.WRONG_PERFORMANCE, verdictOf().kind)
        assertEquals(EntryStatus.READY, entryStatus(DoorListFixtures.ticketCode))
        assertEquals(UploadState.NOT_NEEDED, scans.all.single().uploadState)
    }

    @Test
    fun `401 clears the pairing, returns Unpaired and stores nothing`() = runTest {
        client.scanAnswer = ApiResult.Unauthorized("This scanner is not paired or has been revoked.")

        assertSame(ScanFlowResult.Unpaired, service.scan(DocExamples.TICKET_URL))
        assertNull(pairing.current())
        assertTrue(scans.all.isEmpty())
        assertEquals(0, scheduler.uploadRequests)
    }

    @Test
    fun `a 4xx other than 401 and 429 is red with the server's message and is not queued`() = runTest {
        client.scanAnswer = ApiResult.ServerRejected(422, "invalid", "ticket_token is missing.")

        val verdict = verdictOf()

        assertEquals(VerdictColour.RED, verdict.colour)
        assertEquals("ticket_token is missing.", verdict.message)
        val stored = scans.all.single()
        assertEquals(UploadState.NOT_NEEDED, stored.uploadState)
        assertNull(stored.ticketToken)
        assertEquals(0, scheduler.uploadRequests)
    }

    @Test
    fun `a 4xx with no message is red with the default box office message`() = runTest {
        client.scanAnswer = ApiResult.ServerRejected(400, null, null)

        val verdict = verdictOf()

        assertEquals(VerdictColour.RED, verdict.colour)
        assertEquals(ScanStrings.MESSAGE_SEE_BOX_OFFICE, verdict.message)
    }

    // --- Server cannot answer: judged from the door list and queued ---

    private suspend fun assertJudgedOfflineAndQueued(answer: ApiResult<ScanOutcome>) {
        client.scanAnswer = answer

        val verdict = verdictOf()

        assertEquals("for $answer", VerdictKind.ADMITTED, verdict.kind)
        assertTrue(verdict.isOffline)
        val stored = scans.all.single()
        assertEquals(UploadState.QUEUED, stored.uploadState)
        assertEquals(DocExamples.TICKET_TOKEN, stored.ticketToken)
        assertTrue(stored.wasOffline)
        assertEquals(1, scheduler.uploadRequests)
    }

    @Test
    fun `unreachable server is judged from the door list and queued with its token`() = runTest {
        assertJudgedOfflineAndQueued(ApiResult.Unreachable(IOException("timeout")))
    }

    @Test
    fun `429 is judged from the door list and queued`() = runTest {
        assertJudgedOfflineAndQueued(ApiResult.RateLimited("Too many requests."))
    }

    @Test
    fun `500 is judged from the door list and queued`() = runTest {
        assertJudgedOfflineAndQueued(ApiResult.ServerRejected(500, null, null))
    }

    @Test
    fun `503 is judged from the door list and queued`() = runTest {
        assertJudgedOfflineAndQueued(ApiResult.ServerRejected(503, "unavailable", "Down for maintenance"))
    }

    @Test
    fun `an unparseable answer is judged from the door list and queued`() = runTest {
        assertJudgedOfflineAndQueued(ApiResult.Malformed("ScanOutcome"))
    }

    @Test
    fun `the live attempt and the queued row share one client scan id`() = runTest {
        client.scanAnswer = ApiResult.Unreachable(IOException("timeout"))

        service.scan(DocExamples.TICKET_URL)

        assertEquals(1, idsIssued)
        assertEquals("scan-1", client.scansSent.single().clientScanId)
        assertEquals("scan-1", scans.all.single().clientScanId)
    }

    @Test
    fun `with no network reported there is no live call at all`() = runTest {
        online = false

        val verdict = verdictOf()

        assertTrue(client.scansSent.isEmpty())
        assertEquals(VerdictKind.ADMITTED, verdict.kind)
        assertTrue(verdict.isOffline)
        assertEquals(UploadState.QUEUED, scans.all.single().uploadState)
        assertNotNull(scans.all.single().ticketToken)
        assertEquals(1, scheduler.uploadRequests)
    }

    // --- Offline repeat rules ---

    @Test
    fun `offline, a second scan on this phone of an admitted code is yellow`() = runTest {
        online = false

        assertEquals(VerdictKind.ADMITTED, verdictOf().kind)
        val second = verdictOf()

        assertEquals(VerdictKind.ALREADY_ADMITTED, second.kind)
        assertEquals(VerdictColour.YELLOW, second.colour)
        assertEquals(ScanStrings.MESSAGE_ALREADY_SCANNED_HERE, second.message)
        assertEquals(2, scans.all.count { it.uploadState == UploadState.QUEUED })
    }

    @Test
    fun `offline, a code first scanned at the wrong time does not make a later in-window scan yellow`() = runTest {
        online = false
        clock.now = DoorListFixtures.MATINEE_AT.toInstant()

        assertEquals(VerdictKind.WRONG_PERFORMANCE, verdictOf().kind)

        clock.advance(Duration.between(DoorListFixtures.MATINEE_AT, DoorListFixtures.EVENING_AT.minusMinutes(5)))
        val later = verdictOf()

        assertEquals(VerdictKind.ADMITTED, later.kind)
        assertEquals(VerdictColour.GREEN, later.colour)
    }

    @Test
    fun `offline, admitting one code does not make a different code yellow`() = runTest {
        online = false

        verdictOf(DocExamples.TICKET_TOKEN)
        val other = verdictOf(DocExamples.OTHER_TICKET_TOKEN)

        assertEquals(VerdictKind.ADMITTED, other.kind)
    }

    @Test
    fun `after a live admission an offline scan of the same code is yellow from the used entry`() = runTest {
        client.scanAnswer = ApiResult.Success(ScanOutcome(result = "admitted"))
        verdictOf()

        online = false
        val offline = verdictOf()

        assertEquals(VerdictKind.ALREADY_ADMITTED, offline.kind)
    }
}
