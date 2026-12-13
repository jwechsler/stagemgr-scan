package org.theaterwit.stagemgrscan.scan

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.fakes.FakeScannerClient
import org.theaterwit.stagemgrscan.fakes.InMemoryDoorListRepository
import org.theaterwit.stagemgrscan.fakes.InMemoryPairingStore
import org.theaterwit.stagemgrscan.fakes.InMemoryScanRepository
import org.theaterwit.stagemgrscan.fakes.MutableClock
import org.theaterwit.stagemgrscan.fakes.RecordingScheduler
import org.theaterwit.stagemgrscan.pairing.StoredPairing
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.EVENING_AT
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.doorList
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.reservedTicket
import org.theaterwit.stagemgrscan.scan.DoorListFixtures.ticketCode
import org.theaterwit.stagemgrscan.store.DoorListMeta
import org.theaterwit.stagemgrscan.store.StoredDoorList
import org.theaterwit.stagemgrscan.store.UploadState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Contract: a development server judges every scan's admission window against its pretend
 * time; offline, the app does the same with the pretend time stored with the list.
 */
class OfflineJudgePretendTimeTest {
    /** Half an hour before the 7:30 PM evening show: inside its 90-minute window. */
    private val pretendInWindow = EVENING_AT.minusMinutes(30)

    /** 1:00 PM: more than 90 minutes before the evening show. */
    private val pretendOutsideWindow = EVENING_AT.minusHours(6).minusMinutes(30)

    /** Months after the performance: far outside any window of the real clock. */
    private val realMonthsAway: Instant = EVENING_AT.plusMonths(3).toInstant()

    private fun kind(list: OfflineDoorList, scannedAt: Instant) =
        OfflineJudge.judge(DocExamples.TICKET_URL, list, emptySet(), scannedAt).kind

    @Test
    fun `a ready entry within the window of the pretend time is admitted though the real scan time is months away`() {
        val list = doorList(reservedTicket(ticketCode), pretendTime = pretendInWindow.toString())

        assertEquals(VerdictKind.ADMITTED, kind(list, realMonthsAway))
    }

    @Test
    fun `a ready entry outside the pretend window is wrong performance though the real scan time is in the real window`() {
        val list = doorList(reservedTicket(ticketCode), pretendTime = pretendOutsideWindow.toString())

        assertEquals(VerdictKind.WRONG_PERFORMANCE, kind(list, EVENING_AT.minusMinutes(10).toInstant()))
    }

    @Test
    fun `without a pretend time the real scan time decides, as before`() {
        val list = doorList(reservedTicket(ticketCode))

        assertEquals(VerdictKind.ADMITTED, kind(list, EVENING_AT.minusMinutes(10).toInstant()))
        assertEquals(VerdictKind.WRONG_PERFORMANCE, kind(list, realMonthsAway))
    }

    @Test
    fun `the judging instant is the pretend time when the list has one and the real scan time otherwise`() {
        val real = Instant.parse("2026-12-13T01:00:00Z")

        assertEquals(real, OfflineJudge.judgingInstant(doorList(reservedTicket(ticketCode)), real))
        assertEquals(
            pretendInWindow.toInstant(),
            OfflineJudge.judgingInstant(doorList(reservedTicket(ticketCode), pretendTime = pretendInWindow.toString()), real),
        )
    }

    @Test
    fun `an offline scan judged on the pretend time is still recorded at the real scan time`() = runTest {
        val zone = ZoneId.of("America/Chicago")
        val clock = MutableClock(realMonthsAway, zone)
        val doorLists = InMemoryDoorListRepository(
            StoredDoorList(
                DoorListMeta(LocalDate.of(2026, 12, 12), null, realMonthsAway),
                doorList(reservedTicket(ticketCode), pretendTime = pretendInWindow.toString()),
            ),
        )
        val scans = InMemoryScanRepository()
        val pairing = InMemoryPairingStore(StoredPairing(DocExamples.SERVER, DocExamples.DEVICE_TOKEN, 7, "Lobby phone 1"))
        val service = ScanService(FakeScannerClient(), pairing, doorLists, scans, RecordingScheduler(), clock, isOnline = { false }) {
            "scan-1"
        }

        val verdict = (service.scan(DocExamples.TICKET_URL) as ScanFlowResult.Verdict).verdict

        assertEquals(VerdictKind.ADMITTED, verdict.kind)
        val record = scans.all.single()
        assertEquals(UploadState.QUEUED, record.uploadState)
        assertEquals(realMonthsAway, record.scannedAt)
    }
}
