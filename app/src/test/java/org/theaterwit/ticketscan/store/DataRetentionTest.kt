package org.theaterwit.ticketscan.store

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.theaterwit.ticketscan.fakes.InMemoryDoorListRepository
import org.theaterwit.ticketscan.fakes.InMemoryScanRepository
import org.theaterwit.ticketscan.scan.DoorListFixtures
import org.theaterwit.ticketscan.scan.ScanVerdict
import org.theaterwit.ticketscan.scan.VerdictKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DataRetentionTest {
    private val zone = ZoneId.of("America/Chicago")
    private val today = LocalDate.of(2026, 12, 12)
    private val scans = InMemoryScanRepository()

    private fun doorListFor(date: LocalDate) = InMemoryDoorListRepository(
        StoredDoorList(
            DoorListMeta(date, null, date.atStartOfDay(zone).toInstant()),
            DoorListFixtures.doorList(DoorListFixtures.reservedTicket(DoorListFixtures.ticketCode)),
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
