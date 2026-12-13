package org.theaterwit.stagemgrscan.store

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.theaterwit.stagemgrscan.fakes.InMemoryDoorListRepository
import org.theaterwit.stagemgrscan.fakes.InMemoryScanRepository
import org.theaterwit.stagemgrscan.scan.DoorListFixtures
import org.theaterwit.stagemgrscan.scan.ScanVerdict
import org.theaterwit.stagemgrscan.scan.VerdictKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DataRetentionTest {
    private val zone = ZoneId.of("America/Chicago")
    private val today = LocalDate.of(2026, 12, 12)
    private val scans = InMemoryScanRepository()

    private fun doorListFor(date: LocalDate, pretendTime: String? = null) = InMemoryDoorListRepository(
        StoredDoorList(
            DoorListMeta(date, null, date.atStartOfDay(zone).toInstant()),
            DoorListFixtures.doorList(DoorListFixtures.reservedTicket(DoorListFixtures.ticketCode), pretendTime = pretendTime),
        ),
    )

    private fun at(local: String): Instant = ZonedDateTime.of(java.time.LocalDateTime.parse(local), zone).toInstant()

    private fun scan(id: String, at: Instant, state: UploadState) = ScanRecord(
        clientScanId = id,
        scannedAt = at,
        tokenDigest = "digest-$id",
        ticketToken = if (state == UploadState.QUEUED) "token-$id" else null,
        verdictKind = VerdictKind.ADMITTED,
        headline = ScanVerdict.headlineFor(VerdictKind.ADMITTED),
        message = "Admitted",
        holderName = "Pat Example",
        seatsLine = null,
        production = null,
        wasOffline = state != UploadState.NOT_NEEDED,
        uploadState = state,
    )

    @Test
    fun `a door list dated before today is deleted`() = runTest {
        val doorLists = doorListFor(today.minusDays(1))

        DataRetention(doorLists, scans, zone).purgeOld(today)

        assertNull(doorLists.load())
    }

    @Test
    fun `today's door list is kept`() = runTest {
        val doorLists = doorListFor(today)

        DataRetention(doorLists, scans, zone).purgeOld(today)

        assertNotNull(doorLists.load())
    }

    @Test
    fun `a door list with a pretend time is kept though its date is not today`() = runTest {
        val past = doorListFor(today.minusMonths(2), pretendTime = "2026-10-12T13:00:00-05:00")
        val future = doorListFor(LocalDate.of(2027, 2, 17), pretendTime = "2027-02-17T13:00:00-06:00")

        DataRetention(past, scans, zone).purgeOld(today)
        DataRetention(future, scans, zone).purgeOld(today)

        assertNotNull(past.load())
        assertNotNull(future.load())
    }

    @Test
    fun `a door list with a pretend time is still deleted on unpair`() = runTest {
        val doorLists = doorListFor(today.minusDays(3), pretendTime = "2026-12-09T13:00:00-06:00")

        doorLists.deleteAll()

        assertNull(doorLists.load())
    }

    @Test
    fun `the stale rule spares only pretend-time lists`() {
        assertTrue(DataRetention.isDoorListStale(today.minusDays(1), hasPretendTime = false, today))
        assertTrue("an unreadable date goes", DataRetention.isDoorListStale(null, hasPretendTime = false, today))
        assertFalse(DataRetention.isDoorListStale(today, hasPretendTime = false, today))
        assertFalse(DataRetention.isDoorListStale(today.minusDays(1), hasPretendTime = true, today))
        assertFalse(DataRetention.isDoorListStale(null, hasPretendTime = true, today))
    }

    @Test
    fun `a pretend-time list does not change scan retention`() = runTest {
        scans.add(scan("yesterday-uploaded", at("2026-12-11T20:00:00"), UploadState.UPLOADED))
        scans.add(scan("today-evening", at("2026-12-12T19:10:00"), UploadState.UPLOADED))

        DataRetention(doorListFor(today.minusDays(5), pretendTime = "2026-12-07T13:00:00-06:00"), scans, zone).purgeOld(today)

        assertEquals(setOf("today-evening"), scans.all.map { it.clientScanId }.toSet())
    }

    @Test
    fun `scans from earlier days are deleted except those still queued, and today's are kept`() = runTest {
        // 11:30 PM yesterday in the theater's zone is already "today" in UTC: it must still go.
        scans.add(scan("late-yesterday-live", at("2026-12-11T23:30:00"), UploadState.NOT_NEEDED))
        scans.add(scan("yesterday-uploaded", at("2026-12-11T20:00:00"), UploadState.UPLOADED))
        scans.add(scan("yesterday-refused", at("2026-12-11T20:01:00"), UploadState.REFUSED))
        scans.add(scan("yesterday-queued", at("2026-12-11T20:02:00"), UploadState.QUEUED))
        scans.add(scan("today-early", at("2026-12-12T00:00:00"), UploadState.NOT_NEEDED))
        scans.add(scan("today-evening", at("2026-12-12T19:10:00"), UploadState.UPLOADED))

        DataRetention(doorListFor(today), scans, zone).purgeOld(today)

        assertEquals(
            setOf("yesterday-queued", "today-early", "today-evening"),
            scans.all.map { it.clientScanId }.toSet(),
        )
        assertEquals("token-yesterday-queued", scans.all.single { it.clientScanId == "yesterday-queued" }.ticketToken)
    }
}
