package org.theaterwit.stagemgrscan.ui.scan

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.theaterwit.stagemgrscan.api.ApiResult
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.fakes.FakeScannerClient
import org.theaterwit.stagemgrscan.fakes.InMemoryDoorListRepository
import org.theaterwit.stagemgrscan.fakes.InMemoryPairingStore
import org.theaterwit.stagemgrscan.fakes.InMemoryScanRepository
import org.theaterwit.stagemgrscan.fakes.RecordingScheduler
import org.theaterwit.stagemgrscan.pairing.PairingState
import org.theaterwit.stagemgrscan.pairing.StoredPairing
import org.theaterwit.stagemgrscan.scan.ScanFlowResult
import org.theaterwit.stagemgrscan.scan.ScanService
import org.theaterwit.stagemgrscan.scan.ScanVerdict
import org.theaterwit.stagemgrscan.scan.VerdictColour
import org.theaterwit.stagemgrscan.scan.VerdictKind
import org.theaterwit.stagemgrscan.ui.AppViewModel
import org.theaterwit.stagemgrscan.ui.Destination
import org.theaterwit.stagemgrscan.ui.NavState
import org.theaterwit.stagemgrscan.ui.common.DisplayTime
import org.theaterwit.stagemgrscan.ui.result.ResultFeedback
import org.theaterwit.stagemgrscan.ui.result.ResultPresenter
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ScanViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val time = DisplayTime(ZoneId.of("America/Chicago"))
    private val queued = MutableStateFlow(0)
    private val lastSync = MutableStateFlow<Instant?>(null)
    private val pairingState = MutableStateFlow<PairingState>(PairingState.Paired("Lobby phone 1", DocExamples.SERVER))
    private val pretendTime = MutableStateFlow<OffsetDateTime?>(null)
    private val sources = ScanSources(MutableStateFlow(true), queued, lastSync, pairingState, pretendTime)

    private class RecordingFeedback : ResultFeedback {
        val played = mutableListOf<VerdictColour>()
        override fun play(colour: VerdictColour) {
            played += colour
        }

        override fun release() = Unit
    }

    private val feedback = RecordingFeedback()

    /** Texts the view model asked to scan; each scan waits until the test completes [nextAnswer]. */
    private val scanned = mutableListOf<String>()
    private var nextAnswer: CompletableDeferred<ScanFlowResult> = CompletableDeferred()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun verdict(kind: VerdictKind) = ScanFlowResult.Verdict(
        ScanVerdict(kind = kind, headline = ScanVerdict.headlineFor(kind), message = "msg"),
    )

    private fun TestScope.viewModel(scan: suspend (String) -> ScanFlowResult = { text ->
        scanned += text
        nextAnswer.await()
    }): ScanViewModel {
        val vm = ScanViewModel(scan, sources, ResultPresenter(time), time, feedback) { testScheduler.currentTime }
        backgroundScope.launch { vm.state.collect {} }
        runCurrent()
        return vm
    }

    private fun TestScope.scanAndAnswer(vm: ScanViewModel, text: String, answer: ScanFlowResult) {
        nextAnswer = CompletableDeferred()
        vm.onQr(text)
        runCurrent()
        nextAnswer.complete(answer)
        runCurrent()
    }

    @Test
    fun `green dismisses itself after the auto-dismiss delay`() = runTest(dispatcher) {
        val vm = viewModel()
        scanAndAnswer(vm, "a", verdict(VerdictKind.ADMITTED))
        assertEquals(VerdictColour.GREEN, vm.state.value.result?.colour)
        assertEquals(listOf(VerdictColour.GREEN), feedback.played)

        advanceTimeBy(ScanViewModel.AUTO_DISMISS_MS - 1)
        runCurrent()
        assertNotNull("still showing just before the delay", vm.state.value.result)

        advanceTimeBy(1)
        runCurrent()
        assertNull(vm.state.value.result)
    }

    @Test
    fun `yellow and red stay until tapped`() = runTest(dispatcher) {
        val vm = viewModel()
        for ((index, kind) in listOf(VerdictKind.ALREADY_ADMITTED, VerdictKind.WRONG_PERFORMANCE, VerdictKind.NOT_VALID).withIndex()) {
            scanAndAnswer(vm, "code-$index", verdict(kind))
            advanceTimeBy(ScanViewModel.AUTO_DISMISS_MS * 10)
            runCurrent()
            assertEquals("$kind", kind.colour, vm.state.value.result?.colour)

            vm.dismiss()
            runCurrent()
            assertNull(vm.state.value.result)
        }
    }

    @Test
    fun `frames are ignored while a scan is in flight`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onQr("a")
        runCurrent()
        assertTrue(vm.state.value.isChecking)

        vm.onQr("a")
        vm.onQr("b")
        runCurrent()

        assertEquals(listOf("a"), scanned)
    }

    @Test
    fun `frames are ignored while a result is showing`() = runTest(dispatcher) {
        val vm = viewModel()
        scanAndAnswer(vm, "a", verdict(VerdictKind.NOT_VALID))

        vm.onQr("b")
        runCurrent()

        assertEquals(listOf("a"), scanned)
        assertFalse(vm.state.value.isChecking)
    }

    @Test
    fun `the same text is ignored for the cooldown after dismissal and accepted after it`() = runTest(dispatcher) {
        val vm = viewModel()
        scanAndAnswer(vm, "a", verdict(VerdictKind.NOT_VALID))
        vm.dismiss()
        runCurrent()

        advanceTimeBy(ScanGate.REPEAT_IGNORE_MS - 1)
        vm.onQr("a")
        runCurrent()
        assertEquals(listOf("a"), scanned)

        advanceTimeBy(1)
        vm.onQr("a")
        runCurrent()
        assertEquals(listOf("a", "a"), scanned)
    }

    @Test
    fun `different text is accepted at once after dismissal`() = runTest(dispatcher) {
        val vm = viewModel()
        scanAndAnswer(vm, "a", verdict(VerdictKind.NOT_VALID))
        vm.dismiss()
        runCurrent()

        vm.onQr("b")
        runCurrent()

        assertEquals(listOf("a", "b"), scanned)
    }

    @Test
    fun `the green auto-dismissal starts the cooldown for that text`() = runTest(dispatcher) {
        val vm = viewModel()
        scanAndAnswer(vm, "a", verdict(VerdictKind.ADMITTED))
        advanceTimeBy(ScanViewModel.AUTO_DISMISS_MS)
        runCurrent()
        assertNull(vm.state.value.result)

        vm.onQr("a")
        runCurrent()
        assertEquals(listOf("a"), scanned)

        advanceTimeBy(ScanGate.REPEAT_IGNORE_MS)
        vm.onQr("a")
        runCurrent()
        assertEquals(listOf("a", "a"), scanned)
    }

    @Test
    fun `an Unpaired answer shows no result and the app moves to the pair screen with the notice`() = runTest(dispatcher) {
        val pairing = InMemoryPairingStore(StoredPairing(DocExamples.SERVER, DocExamples.DEVICE_TOKEN, 7, "Lobby phone 1"))
        val client = FakeScannerClient().apply { scanAnswer = ApiResult.Unauthorized("revoked") }
        val service = ScanService(
            client, pairing, InMemoryDoorListRepository(), InMemoryScanRepository(), RecordingScheduler(),
            Clock.systemUTC(),
        )
        val app = AppViewModel(pairing.state)
        runCurrent()
        assertEquals(NavState(Destination.SCAN), app.nav.value)
        val vm = viewModel(service::scan)

        vm.onQr(DocExamples.TICKET_URL)
        runCurrent()

        assertNull(vm.state.value.result)
        assertFalse(vm.state.value.isChecking)
        assertEquals(NavState(Destination.PAIR, showUnpairedNotice = true), app.nav.value)
        assertTrue(feedback.played.isEmpty())
    }

    @Test
    fun `header carries the queue count and has no list time when never synced`() = runTest(dispatcher) {
        val vm = viewModel()

        assertEquals(0, vm.state.value.header.queuedScanCount)
        assertNull(vm.state.value.header.listUpdatedAt)
        assertEquals("Lobby phone 1", vm.state.value.header.deviceName)

        queued.value = 3
        lastSync.value = Instant.parse("2026-12-13T01:02:00Z")
        runCurrent()

        assertEquals(3, vm.state.value.header.queuedScanCount)
        assertEquals("7:02 PM", vm.state.value.header.listUpdatedAt)
    }

    @Test
    fun `header has no test clock without a pretend time`() = runTest(dispatcher) {
        val vm = viewModel()

        assertNull(vm.state.value.header.testClock)
    }

    @Test
    fun `header shows the test clock in the offset the server sent, and drops it when the list loses it`() = runTest(dispatcher) {
        val vm = viewModel()

        // The phone's zone is Chicago; the server's offset is what the line must show.
        pretendTime.value = OffsetDateTime.parse("2027-02-17T13:00:00-08:00")
        runCurrent()
        assertEquals("Wed Feb 17, 1:00 PM", vm.state.value.header.testClock)

        pretendTime.value = null
        runCurrent()
        assertNull(vm.state.value.header.testClock)
    }

    @Test
    fun `an offline result shows the waiting count`() = runTest(dispatcher) {
        val vm = viewModel()
        queued.value = 2
        val offline = ScanVerdict(
            kind = VerdictKind.NOT_VALID,
            headline = ScanVerdict.headlineFor(VerdictKind.NOT_VALID),
            message = "Not on today's list",
            isOffline = true,
        )
        scanAndAnswer(vm, "a", ScanFlowResult.Verdict(offline))

        assertEquals(2, vm.state.value.result?.offlineWaitingCount)
    }

    // --- The device's venue in the header ---

    @Test
    fun `the header shows no venue for a device covering all venues`() = runTest(dispatcher) {
        val vm = viewModel()

        assertNull(vm.state.value.header.venueName)
    }

    @Test
    fun `the header shows the device's venue and follows a reassignment`() = runTest(dispatcher) {
        pairingState.value = PairingState.Paired("Lobby phone 1", DocExamples.SERVER, "Studio Two")
        val vm = viewModel()
        assertEquals("Studio Two", vm.state.value.header.venueName)

        pairingState.value = PairingState.Paired("Lobby phone 1", DocExamples.SERVER, "Studio One")
        runCurrent()
        assertEquals("Studio One", vm.state.value.header.venueName)

        pairingState.value = PairingState.Paired("Lobby phone 1", DocExamples.SERVER, null)
        runCurrent()
        assertNull(vm.state.value.header.venueName)
    }
}
