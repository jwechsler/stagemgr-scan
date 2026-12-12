package org.theaterwit.ticketscan.sync

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.theaterwit.ticketscan.api.ApiJson
import org.theaterwit.ticketscan.api.ApiResult
import org.theaterwit.ticketscan.api.DocExamples
import org.theaterwit.ticketscan.api.DoorList
import org.theaterwit.ticketscan.fakes.FakeScannerClient
import org.theaterwit.ticketscan.fakes.InMemoryDoorListRepository
import org.theaterwit.ticketscan.fakes.InMemoryPairingStore
import org.theaterwit.ticketscan.fakes.InMemoryScanRepository
import org.theaterwit.ticketscan.pairing.StoredPairing
import org.theaterwit.ticketscan.store.DataRetention
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class BackgroundSyncTest {
    private val zone = ZoneId.of("America/Chicago")
    private val clock = Clock.fixed(Instant.parse("2026-12-13T00:00:00Z"), zone)
    private val client = FakeScannerClient()
    private val pairing = InMemoryPairingStore(StoredPairing(DocExamples.SERVER, DocExamples.DEVICE_TOKEN, 7, "Lobby phone 1"))
    private val doorLists = InMemoryDoorListRepository()
    private val scans = InMemoryScanRepository()
    private val background = BackgroundSync(
        pairing,
        QueueUploader(client, pairing, scans, doorLists, clock),
        DoorListSync(client, pairing, doorLists, DataRetention(doorLists, scans, zone), clock),
    )

    @Test
    fun `an unpaired phone does nothing`() = runTest {
        pairing.clear()

        assertEquals(BackgroundSyncOutcome.DONE, background.run())
        assertEquals(0, client.doorListCalls)
    }

    @Test
    fun `an empty queue and a good list is done`() = runTest {
        client.doorListAnswer = ApiResult.Success(ApiJson.decodeFromString(DoorList.serializer(), DocExamples.DOOR_LIST))

        assertEquals(BackgroundSyncOutcome.DONE, background.run())
        assertEquals(1, client.doorListCalls)
    }

    @Test
    fun `an unreachable door list asks for a retry`() = runTest {
        client.doorListAnswer = ApiResult.Unreachable(IOException("timeout"))

        assertEquals(BackgroundSyncOutcome.RETRY, background.run())
    }

    @Test
    fun `a revoked phone stops`() = runTest {
        client.doorListAnswer = ApiResult.Unauthorized(null)

        assertEquals(BackgroundSyncOutcome.STOP, background.run())
    }
}
