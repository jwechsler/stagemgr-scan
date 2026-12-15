package org.theaterwit.stagemgrscan.sync

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.theaterwit.stagemgrscan.api.ApiJson
import org.theaterwit.stagemgrscan.api.ApiResult
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.api.DoorList
import org.theaterwit.stagemgrscan.fakes.FakeScannerClient
import org.theaterwit.stagemgrscan.fakes.InMemoryDoorListRepository
import org.theaterwit.stagemgrscan.fakes.InMemoryPairingStore
import org.theaterwit.stagemgrscan.fakes.InMemoryScanRepository
import org.theaterwit.stagemgrscan.pairing.PairingState
import org.theaterwit.stagemgrscan.pairing.StoredPairing
import org.theaterwit.stagemgrscan.scan.DoorListFixtures
import org.theaterwit.stagemgrscan.store.DataRetention
import org.theaterwit.stagemgrscan.store.DoorListMeta
import org.theaterwit.stagemgrscan.store.StoredDoorList
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

class DoorListSyncTest {
    private val zone = ZoneId.of("America/Chicago")
    private val clock = Clock.fixed(DoorListFixtures.EVENING_AT.minusHours(2).toInstant(), zone)
    private val earlier = clock.instant().minus(Duration.ofMinutes(15))
    private val client = FakeScannerClient()
    private val pairing = InMemoryPairingStore(StoredPairing(DocExamples.SERVER, DocExamples.DEVICE_TOKEN, 7, "Lobby phone 1"))
    private val oldCode = DoorListFixtures.otherCode
    private val doorLists = InMemoryDoorListRepository(
        StoredDoorList(
            DoorListMeta(LocalDate.of(2026, 12, 12), null, earlier),
            DoorListFixtures.doorList(DoorListFixtures.reservedTicket(oldCode)),
        ),
    )
    private val scans = InMemoryScanRepository()
    private val sync = DoorListSync(client, pairing, doorLists, DataRetention(doorLists, scans, zone), clock)

    private val newList: DoorList = ApiJson.decodeFromString(
        DoorList.serializer(),
        """
        {
          "generated_at": "2026-12-12T17:00:00-06:00",
          "date": "2026-12-12",
          "admission_window_seconds": 5400,
          "performances": [
            { "id": 912, "production": "Sample Production", "performance_at": "2026-12-12T19:30:00-06:00" }
          ],
          "tickets": [
            { "token_digest": "${DoorListFixtures.ticketCode.digest}", "order_id": 4821, "performance_id": 912,
              "performance_at": "2026-12-12T19:30:00-06:00", "holder_name": "Pat Example",
              "seating": "reserved", "seats": ["C-4", "C-5"], "status": "ready" }
          ]
        }
        """,
    )

    @Test
    fun `a successful sync replaces the stored list and records the sync time`() = runTest {
        client.doorListAnswer = ApiResult.Success(newList)

        val result = sync.sync()

        assertEquals(DoorListSyncResult.Synced(performanceCount = 1, ticketCount = 1, syncedAt = clock.instant()), result)
        val stored = doorLists.load()!!
        assertNull("old entries are gone", stored.find(oldCode.digest))
        assertNotNull(stored.find(DoorListFixtures.ticketCode.digest))
        assertEquals(Duration.ofSeconds(5400), stored.admissionWindow)
        assertEquals(clock.instant(), doorLists.lastSyncedAt.first())
        assertEquals(LocalDate.of(2026, 12, 12), doorLists.stored!!.meta.date)
    }

    @Test
    fun `an unauthorized answer clears the pairing and leaves the old list in place`() = runTest {
        client.doorListAnswer = ApiResult.Unauthorized("revoked")

        assertSame(DoorListSyncResult.Unauthorized, sync.sync())
        assertNull(pairing.current())
        assertNotNull(doorLists.load()!!.find(oldCode.digest))
        assertEquals(earlier, doorLists.lastSyncedAt.first())
    }

    @Test
    fun `an unreachable server leaves the old list and sync time in place`() = runTest {
        client.doorListAnswer = ApiResult.Unreachable(IOException("timeout"))

        assertSame(DoorListSyncResult.Unreachable, sync.sync())
        assertNotNull(doorLists.load()!!.find(oldCode.digest))
        assertEquals(earlier, doorLists.lastSyncedAt.first())
        assertNotNull(pairing.current())
    }

    @Test
    fun `a 5xx is a retryable failure that keeps the old list`() = runTest {
        client.doorListAnswer = ApiResult.ServerRejected(503, null, null)

        val result = sync.sync() as DoorListSyncResult.Failed

        assertTrue(result.isRetryable)
        assertEquals(DoorListSync.MESSAGE_FAILED, result.message)
        assertNotNull(doorLists.load()!!.find(oldCode.digest))
    }

    @Test
    fun `a list with an unreadable date is refused and the old list kept`() = runTest {
        client.doorListAnswer = ApiResult.Success(newList.copy(date = "not a date"))

        val result = sync.sync() as DoorListSyncResult.Failed

        assertFalse(result.isRetryable)
        assertNotNull(doorLists.load()!!.find(oldCode.digest))
    }

    @Test
    fun `latestResult starts null, holds each sync result and is null again after forgetLatestResult`() = runTest {
        assertNull(sync.latestResult.value)

        client.doorListAnswer = ApiResult.Unreachable(IOException("timeout"))
        val first = sync.sync()
        assertSame(first, sync.latestResult.value)

        client.doorListAnswer = ApiResult.Success(newList)
        val second = sync.sync()
        assertEquals(second, sync.latestResult.value)
        assertTrue(second is DoorListSyncResult.Synced)

        sync.forgetLatestResult()
        assertNull(sync.latestResult.value)
    }

    // --- The device's venue follows the door list ---

    private val venueList: DoorList = ApiJson.decodeFromString(DoorList.serializer(), DocExamples.DOOR_LIST_FOR_VENUE)

    @Test
    fun `a synced door list that names a venue sets the device's venue`() = runTest {
        client.doorListAnswer = ApiResult.Success(venueList)

        sync.sync()

        assertEquals("Studio Two", pairing.current()?.venueName)
        assertEquals(PairingState.Paired("Lobby phone 1", DocExamples.SERVER, "Studio Two"), pairing.state.value)
    }

    @Test
    fun `a later door list for another venue replaces the venue set at pairing`() = runTest {
        pairing.updateVenue("Studio One")
        client.doorListAnswer = ApiResult.Success(venueList)

        sync.sync()

        assertEquals("Studio Two", pairing.current()?.venueName)
    }

    @Test
    fun `a later door list without a venue means the device now covers all venues`() = runTest {
        pairing.updateVenue("Studio Two")
        client.doorListAnswer = ApiResult.Success(newList)

        sync.sync()

        assertNull(pairing.current()?.venueName)
        assertEquals(PairingState.Paired("Lobby phone 1", DocExamples.SERVER, null), pairing.state.value)
    }

    @Test
    fun `a failed download keeps the venue the phone already has`() = runTest {
        pairing.updateVenue("Studio Two")
        client.doorListAnswer = ApiResult.Unreachable(IOException("no route"))

        sync.sync()

        assertEquals("Studio Two", pairing.current()?.venueName)
    }
}
