package org.theaterwit.stagemgrscan.sync

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.theaterwit.stagemgrscan.api.ApiResult
import org.theaterwit.stagemgrscan.api.BatchItemResult
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.api.ScanOutcome
import org.theaterwit.stagemgrscan.api.ScanRequest
import org.theaterwit.stagemgrscan.fakes.FakeScannerClient
import org.theaterwit.stagemgrscan.fakes.InMemoryDoorListRepository
import org.theaterwit.stagemgrscan.fakes.InMemoryPairingStore
import org.theaterwit.stagemgrscan.fakes.InMemoryScanRepository
import org.theaterwit.stagemgrscan.pairing.StoredPairing
import org.theaterwit.stagemgrscan.scan.DoorListFixtures
import org.theaterwit.stagemgrscan.scan.EntryStatus
import org.theaterwit.stagemgrscan.scan.ScanVerdict
import org.theaterwit.stagemgrscan.scan.VerdictKind
import org.theaterwit.stagemgrscan.store.DoorListMeta
import org.theaterwit.stagemgrscan.store.ScanRecord
import org.theaterwit.stagemgrscan.store.StoredDoorList
import org.theaterwit.stagemgrscan.store.UploadState
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class QueueUploaderTest {
    private val zone = ZoneId.of("America/Chicago")
    private val base: Instant = DoorListFixtures.EVENING_AT.minusMinutes(30).toInstant()
    private val clock = Clock.fixed(base.plusSeconds(3600), zone)
    private val client = FakeScannerClient()
    private val pairing = InMemoryPairingStore(StoredPairing(DocExamples.SERVER, DocExamples.DEVICE_TOKEN, 7, "Lobby phone 1"))
    private val scans = InMemoryScanRepository()
    private val doorLists = InMemoryDoorListRepository(
        StoredDoorList(
            DoorListMeta(LocalDate.of(2026, 12, 12), null, base),
            DoorListFixtures.doorList(DoorListFixtures.reservedTicket(DoorListFixtures.ticketCode)),
        ),
    )
    private val uploader = QueueUploader(client, pairing, scans, doorLists, clock)

    private fun queued(
        id: String,
        secondsAfterBase: Long,
        kind: VerdictKind = VerdictKind.ADMITTED,
        token: String = "token-$id",
        digest: String = "digest-$id",
    ) = ScanRecord(
        clientScanId = id,
        scannedAt = base.plusSeconds(secondsAfterBase),
        tokenDigest = digest,
        ticketToken = token,
        verdictKind = kind,
        headline = ScanVerdict.headlineFor(kind),
        message = "offline",
        holderName = "Pat Example",
        seatsLine = "C-4, C-5",
        production = "Sample Production",
        wasOffline = true,
        uploadState = UploadState.QUEUED,
    )

    /** The server answers every item with [result]. */
    private fun answerAll(result: String = "admitted", message: String? = "Admitted") {
        client.batchAnswer = { items ->
            ApiResult.Success(items.map { BatchItemResult.Outcome(it.clientScanId, ScanOutcome(result = result, message = message)) })
        }
    }

    private fun row(id: String) = scans.all.single { it.clientScanId == id }

    @Test
    fun `sends the queue oldest first`() = runTest {
        scans.add(queued("c", 30))
        scans.add(queued("a", 10))
        scans.add(queued("b", 20))
        answerAll()

        uploader.upload()

        assertEquals(listOf("a", "b", "c"), client.batchesSent.single().map(ScanRequest::clientScanId))
    }

    @Test
    fun `sends the stored token and the scan time with an offset`() = runTest {
        scans.add(queued("a", 0, token = DocExamples.TICKET_TOKEN))
        answerAll()

        uploader.upload()

        val sent = client.batchesSent.single().single()
        assertEquals(DocExamples.TICKET_TOKEN, sent.ticketToken)
        assertEquals("2026-12-12T19:00:00-06:00", sent.scannedAt)
    }

    @Test
    fun `splits the queue into batches of at most 500`() = runTest {
        repeat(1001) { scans.add(queued("s%04d".format(it), it.toLong())) }
        answerAll()

        val summary = uploader.upload()

        assertEquals(listOf(500, 500, 1), client.batchesSent.map { it.size })
        assertEquals("s0000", client.batchesSent[0].first().clientScanId)
        assertEquals("s1000", client.batchesSent[2].single().clientScanId)
        assertEquals(1001, summary.uploaded)
        assertEquals(0, summary.stillWaiting)
    }

    @Test
    fun `an answered scan becomes uploaded, forgets its token and keeps the server's result`() = runTest {
        scans.add(queued("a", 0))
        answerAll(result = "admitted", message = "Admitted")

        uploader.upload()

        val stored = row("a")
        assertEquals(UploadState.UPLOADED, stored.uploadState)
        assertNull(stored.ticketToken)
        assertEquals("admitted", stored.serverResult)
        assertEquals("Admitted", stored.serverMessage)
    }

    @Test
    fun `phone admitted and server admitted is not a conflict`() = runTest {
        scans.add(queued("a", 0, kind = VerdictKind.ADMITTED))
        answerAll(result = "admitted")

        val summary = uploader.upload()

        assertFalse(row("a").isConflict)
        assertEquals(0, summary.conflicts)
    }

    @Test
    fun `phone admitted and server already admitted is a conflict`() = runTest {
        scans.add(queued("a", 0, kind = VerdictKind.ADMITTED))
        answerAll(result = "already_admitted", message = "Already admitted")

        val summary = uploader.upload()

        assertTrue(row("a").isConflict)
        assertEquals("already_admitted", row("a").serverResult)
        assertEquals(1, summary.conflicts)
    }

    @Test
    fun `phone wrong performance and server wrong performance is not a conflict`() = runTest {
        scans.add(queued("a", 0, kind = VerdictKind.WRONG_PERFORMANCE))
        answerAll(result = "wrong_performance")

        uploader.upload()

        assertFalse(row("a").isConflict)
    }

    @Test
    fun `phone not valid and server wrong performance for another venue is not a conflict`() = runTest {
        scans.add(queued("a", 0, kind = VerdictKind.NOT_VALID))
        answerAll(result = "wrong_performance", message = "Ticket is for another venue: Studio Two, 12/13/2026 at 7:30PM")

        val summary = uploader.upload()

        assertFalse(row("a").isConflict)
        assertEquals("wrong_performance", row("a").serverResult)
        assertEquals(1, summary.uploaded)
        assertEquals(0, summary.conflicts)
    }

    @Test
    fun `phone admitted and server wrong performance is a conflict`() = runTest {
        scans.add(queued("a", 0, kind = VerdictKind.ADMITTED))
        answerAll(result = "wrong_performance", message = "Ticket is for another venue: Studio Two, 12/13/2026 at 7:30PM")

        val summary = uploader.upload()

        assertTrue(row("a").isConflict)
        assertEquals(1, summary.conflicts)
    }

    @Test
    fun `an uploaded admission marks the door list entry used`() = runTest {
        scans.add(queued("a", 0, digest = DoorListFixtures.ticketCode.digest))
        answerAll(result = "admitted")

        uploader.upload()

        assertEquals(EntryStatus.USED, doorLists.load()!!.find(DoorListFixtures.ticketCode.digest)!!.status)
    }

    @Test
    fun `a refused item becomes refused with the server's message and forgets its token`() = runTest {
        scans.add(queued("a", 0))
        scans.add(queued("b", 1))
        client.batchAnswer = { items ->
            ApiResult.Success(
                listOf(
                    BatchItemResult.Outcome(items[0].clientScanId, ScanOutcome(result = "admitted")),
                    BatchItemResult.Refused(items[1].clientScanId, "invalid", "scanned_at is missing."),
                ),
            )
        }

        val summary = uploader.upload()

        val refused = row("b")
        assertEquals(UploadState.REFUSED, refused.uploadState)
        assertEquals("scanned_at is missing.", refused.serverMessage)
        assertNull(refused.ticketToken)
        assertEquals(UploadSummary(uploaded = 1, conflicts = 0, refused = 1, stillWaiting = 0), summary)
    }

    @Test
    fun `a refused item with no message keeps the error code as its reason`() = runTest {
        scans.add(queued("a", 0))
        client.batchAnswer = { items -> ApiResult.Success(listOf(BatchItemResult.Refused(items[0].clientScanId, "invalid", null))) }

        uploader.upload()

        assertEquals("invalid", row("a").serverMessage)
    }

    private suspend fun assertWholeCallFailureLeavesQueue(answer: ApiResult<List<BatchItemResult>>, expected: UploadFailure) {
        scans.add(queued("a", 0))
        scans.add(queued("b", 1))
        client.batchAnswer = { answer }

        val summary = uploader.upload()

        assertEquals(expected, summary.failure)
        assertEquals(2, summary.stillWaiting)
        assertEquals(0, summary.uploaded)
        scans.all.forEach {
            assertEquals(UploadState.QUEUED, it.uploadState)
            assertNotNull(it.ticketToken)
        }
        assertEquals(1, client.batchesSent.size)
    }

    @Test
    fun `unreachable leaves every scan queued with its token`() = runTest {
        assertWholeCallFailureLeavesQueue(ApiResult.Unreachable(IOException("timeout")), UploadFailure.UNREACHABLE)
    }

    @Test
    fun `a 5xx leaves every scan queued with its token`() = runTest {
        assertWholeCallFailureLeavesQueue(ApiResult.ServerRejected(503, null, null), UploadFailure.SERVER_ERROR)
    }

    @Test
    fun `429 leaves every scan queued with its token`() = runTest {
        assertWholeCallFailureLeavesQueue(ApiResult.RateLimited("slow down"), UploadFailure.RATE_LIMITED)
    }

    @Test
    fun `an unparseable answer leaves every scan queued with its token`() = runTest {
        assertWholeCallFailureLeavesQueue(ApiResult.Malformed("batch answer"), UploadFailure.REJECTED)
    }

    @Test
    fun `401 clears the pairing and leaves the queue`() = runTest {
        assertWholeCallFailureLeavesQueue(ApiResult.Unauthorized("revoked"), UploadFailure.UNAUTHORIZED)
        assertNull(pairing.current())
    }

    @Test
    fun `an answer naming none of the scans sent stops instead of looping`() = runTest {
        scans.add(queued("a", 0))
        client.batchAnswer = { ApiResult.Success(listOf(BatchItemResult.Outcome("someone-else", ScanOutcome(result = "admitted")))) }

        val summary = uploader.upload()

        assertEquals(UploadFailure.REJECTED, summary.failure)
        assertEquals(1, summary.stillWaiting)
        assertEquals(1, client.batchesSent.size)
    }

    @Test
    fun `summary counts uploads, conflicts and refusals`() = runTest {
        scans.add(queued("a", 0, kind = VerdictKind.ADMITTED))
        scans.add(queued("b", 1, kind = VerdictKind.ADMITTED))
        scans.add(queued("c", 2, kind = VerdictKind.ADMITTED))
        scans.add(queued("d", 3))
        client.batchAnswer = { items ->
            ApiResult.Success(
                listOf(
                    BatchItemResult.Outcome(items[0].clientScanId, ScanOutcome(result = "admitted")),
                    BatchItemResult.Outcome(items[1].clientScanId, ScanOutcome(result = "already_admitted")),
                    BatchItemResult.Outcome(items[2].clientScanId, ScanOutcome(result = "not_valid")),
                    BatchItemResult.Refused(items[3].clientScanId, "invalid", "bad"),
                ),
            )
        }

        val summary = uploader.upload()

        assertEquals(UploadSummary(uploaded = 3, conflicts = 2, refused = 1, stillWaiting = 0, failure = null), summary)
    }

    @Test
    fun `a second run after success uploads nothing`() = runTest {
        scans.add(queued("a", 0))
        answerAll()
        uploader.upload()

        val second = uploader.upload()

        assertEquals(1, client.batchesSent.size)
        assertEquals(UploadSummary(uploaded = 0, conflicts = 0, refused = 0, stillWaiting = 0), second)
    }

    @Test
    fun `live scans are never uploaded`() = runTest {
        scans.add(queued("a", 0).copy(uploadState = UploadState.NOT_NEEDED, ticketToken = null, wasOffline = false))

        val summary = uploader.upload()

        assertTrue(client.batchesSent.isEmpty())
        assertEquals(0, summary.stillWaiting)
    }
}
