package org.theaterwit.stagemgrscan.sync

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.theaterwit.stagemgrscan.api.ApiResult
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.fakes.FakeScannerClient
import org.theaterwit.stagemgrscan.fakes.InMemoryDoorListRepository
import org.theaterwit.stagemgrscan.fakes.InMemoryPairingStore
import org.theaterwit.stagemgrscan.fakes.InMemoryScanRepository
import org.theaterwit.stagemgrscan.fakes.MutableClock
import org.theaterwit.stagemgrscan.fakes.RecordingScheduler
import org.theaterwit.stagemgrscan.pairing.StoredPairing
import org.theaterwit.stagemgrscan.scan.DoorListFixtures
import org.theaterwit.stagemgrscan.scan.ScanFlowResult
import org.theaterwit.stagemgrscan.scan.ScanService
import org.theaterwit.stagemgrscan.scan.VerdictKind
import org.theaterwit.stagemgrscan.store.DataRetention
import org.theaterwit.stagemgrscan.store.DoorListMeta
import org.theaterwit.stagemgrscan.store.ScanRecord
import org.theaterwit.stagemgrscan.store.StoredDoorList
import org.theaterwit.stagemgrscan.store.UploadState
import java.time.LocalDate
import java.time.ZoneId

/** The app's reaction to the pairing changing: refresh while paired, forget the door list once not. */
@OptIn(ExperimentalCoroutinesApi::class)
class PairingReactionsTest {
    private val zone = ZoneId.of("America/Chicago")
    private val clock = MutableClock(DoorListFixtures.EVENING_AT.minusMinutes(10).toInstant(), zone)
    private val client = FakeScannerClient()
    private val scans = InMemoryScanRepository()
    private val scheduler = RecordingScheduler()
    private val storedList = StoredDoorList(
        DoorListMeta(LocalDate.of(2026, 12, 12), null, clock.instant()),
        DoorListFixtures.doorList(DoorListFixtures.reservedTicket(DoorListFixtures.ticketCode)),
    )
    private val doorLists = InMemoryDoorListRepository(storedList)

    private fun pairedStore() = InMemoryPairingStore(StoredPairing(DocExamples.SERVER, DocExamples.DEVICE_TOKEN, 7, "Lobby phone 1"))

    private fun doorListSync(pairing: InMemoryPairingStore) =
        DoorListSync(client, pairing, doorLists, DataRetention(doorLists, scans, zone), clock)

    private fun TestScope.startReactions(pairing: InMemoryPairingStore, sync: DoorListSync = doorListSync(pairing)) {
        PairingReactions(pairing.state, doorLists, sync, scheduler, backgroundScope).start()
        runCurrent()
    }

    private val queuedScan = ScanRecord(
        clientScanId = "queued-1", scannedAt = clock.instant(), tokenDigest = DoorListFixtures.ticketCode.digest,
        ticketToken = DoorListFixtures.ticketCode.token, verdictKind = VerdictKind.ADMITTED, headline = "Admitted",
        message = "Admitted", holderName = null, seatsLine = null, production = null, wasOffline = true,
        uploadState = UploadState.QUEUED, serverResult = null, serverMessage = null, isConflict = false,
    )

    @Test
    fun `unpairing deletes the door list and keeps queued scans`() = runTest {
        val pairing = pairedStore()
        scans.add(queuedScan)
        startReactions(pairing)

        pairing.clear()
        runCurrent()

        assertNull(doorLists.stored)
        assertEquals(listOf(queuedScan), scans.all)
        assertFalse(scheduler.periodicRunning)
    }

    @Test
    fun `a 401 from a scan clears the pairing and the door list is deleted`() = runTest {
        val pairing = pairedStore()
        startReactions(pairing)
        val service = ScanService(client, pairing, doorLists, scans, scheduler, clock)
        client.scanAnswer = ApiResult.Unauthorized("This scanner is not paired or has been revoked.")

        assertSame(ScanFlowResult.Unpaired, service.scan(DocExamples.TICKET_URL))
        runCurrent()

        assertNull(pairing.current())
        assertNull(doorLists.stored)
    }

    @Test
    fun `starting unpaired deletes a door list left behind`() = runTest {
        startReactions(InMemoryPairingStore())

        assertNull(doorLists.stored)
    }

    @Test
    fun `staying paired deletes nothing and starts the refresh`() = runTest {
        startReactions(pairedStore())

        assertNotNull(doorLists.stored)
        assertTrue(scheduler.periodicRunning)
        assertEquals(1, scheduler.uploadRequests)
    }

    @Test
    fun `a pairing change forgets the last door list result`() = runTest {
        val pairing = pairedStore()
        val sync = doorListSync(pairing)
        startReactions(pairing, sync)
        client.doorListAnswer = ApiResult.Unreachable(java.io.IOException("timeout"))
        sync.sync()
        assertNotNull(sync.latestResult.value)

        pairing.clear()
        runCurrent()

        assertNull(sync.latestResult.value)
    }
}
