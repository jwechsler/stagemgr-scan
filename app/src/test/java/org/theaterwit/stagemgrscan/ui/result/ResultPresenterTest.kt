package org.theaterwit.stagemgrscan.ui.result

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.theaterwit.stagemgrscan.api.ApiJson
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.api.ScanOutcome
import org.theaterwit.stagemgrscan.scan.FirstAdmission
import org.theaterwit.stagemgrscan.scan.OutcomeMapper
import org.theaterwit.stagemgrscan.scan.ScanVerdict
import org.theaterwit.stagemgrscan.scan.VerdictColour
import org.theaterwit.stagemgrscan.scan.VerdictKind
import org.theaterwit.stagemgrscan.ui.common.DisplayTime
import java.time.OffsetDateTime
import java.time.ZoneId

class ResultPresenterTest {
    private val presenter = ResultPresenter(DisplayTime(ZoneId.of("America/Chicago")))

    private fun verdictFromDoc(json: String): ScanVerdict =
        OutcomeMapper.toVerdict(ApiJson.decodeFromString(ScanOutcome.serializer(), json))

    private fun alreadyAdmitted(first: FirstAdmission?) = ScanVerdict(
        kind = VerdictKind.ALREADY_ADMITTED,
        headline = ScanVerdict.headlineFor(VerdictKind.ALREADY_ADMITTED),
        message = "Already admitted",
        firstAdmitted = first,
    )

    @Test
    fun `a digital first admission names the device and the time`() {
        val ui = presenter.present(verdictFromDoc(DocExamples.ALREADY_ADMITTED), queuedScanCount = 0)

        assertEquals(VerdictColour.YELLOW, ui.colour)
        assertEquals(FirstAdmittedLine.Scanned(time = "7:12 PM", deviceName = "Lobby phone 1"), ui.firstAdmitted)
    }

    @Test
    fun `a paper first admission uses the box office line`() {
        val ui = presenter.present(alreadyAdmitted(FirstAdmission(at = null, via = "paper", by = null)), 0)

        assertEquals(FirstAdmittedLine.Paper, ui.firstAdmitted)
    }

    @Test
    fun `a paper first admission is the box office line even with a time`() {
        val first = FirstAdmission(OffsetDateTime.parse("2026-12-12T18:00:00-06:00"), via = "paper", by = null)

        assertEquals(FirstAdmittedLine.Paper, presenter.present(alreadyAdmitted(first), 0).firstAdmitted)
    }

    @Test
    fun `no first admitted line when nothing is known or the verdict is not already admitted`() {
        assertNull(presenter.present(alreadyAdmitted(FirstAdmission(null, "digital", null)), 0).firstAdmitted)
        assertNull(presenter.present(alreadyAdmitted(null), 0).firstAdmitted)
        assertNull(presenter.present(verdictFromDoc(DocExamples.ADMITTED_RESERVED), 0).firstAdmitted)
    }

    @Test
    fun `an admitted reserved answer shows seats, production and performance time`() {
        val ui = presenter.present(verdictFromDoc(DocExamples.ADMITTED_RESERVED), queuedScanCount = 4)

        assertEquals(VerdictColour.GREEN, ui.colour)
        assertEquals("Pat Example", ui.holderName)
        assertEquals("C-4, C-5", ui.seatsLine)
        assertEquals("Sample Production", ui.production)
        assertEquals("Sat Dec 12, 7:30 PM", ui.performanceTime)
        assertNull("message equal to the headline is not repeated", ui.message)
        assertNull("a live answer shows no waiting count", ui.offlineWaitingCount)
    }

    @Test
    fun `a general admission answer shows the ticket count and the server's message`() {
        val ui = presenter.present(verdictFromDoc(DocExamples.WRONG_PERFORMANCE_GENERAL), 0)

        assertEquals("2 tickets", ui.seatsLine)
        assertEquals("Ticket is for another performance: 12/13/2026 at 7:30PM", ui.message)
    }

    @Test
    fun `an offline verdict shows the queue count`() {
        val offline = alreadyAdmitted(null).copy(isOffline = true)

        assertEquals(5, presenter.present(offline, queuedScanCount = 5).offlineWaitingCount)
    }
}
