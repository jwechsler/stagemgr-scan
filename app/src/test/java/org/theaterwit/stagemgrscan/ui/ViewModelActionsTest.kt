package org.theaterwit.stagemgrscan.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.theaterwit.stagemgrscan.pairing.PairingResult
import org.theaterwit.stagemgrscan.pairing.PairingState
import org.theaterwit.stagemgrscan.sync.DoorListSyncResult
import org.theaterwit.stagemgrscan.sync.UploadFailure
import org.theaterwit.stagemgrscan.sync.UploadSummary
import org.theaterwit.stagemgrscan.ui.pair.PairUiState
import org.theaterwit.stagemgrscan.ui.pair.PairViewModel
import org.theaterwit.stagemgrscan.ui.settings.SettingsActions
import org.theaterwit.stagemgrscan.ui.settings.SettingsMessage
import org.theaterwit.stagemgrscan.ui.settings.SettingsViewModel
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelActionsTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- Pair ---

    @Test
    fun `pair screen ignores further codes while pairing and shows the failure message`() = runTest(dispatcher) {
        val calls = mutableListOf<String>()
        val answer = CompletableDeferred<PairingResult>()
        val vm = PairViewModel { text ->
            calls += text
            answer.await()
        }

        vm.onQr("first")
        vm.onQr("second")
        runCurrent()
        assertEquals(PairUiState.Pairing, vm.state.value)
        assertEquals(listOf("first"), calls)

        answer.complete(PairingResult.Failed(PairingResult.Reason.SERVER_REFUSED, "Ask for a new code"))
        runCurrent()
        assertEquals(PairUiState.Failed("Ask for a new code"), vm.state.value)

        vm.onQr("third")
        assertEquals(listOf("first"), calls)
        vm.tryAgain()
        assertEquals(PairUiState.Scanning, vm.state.value)
    }

    @Test
    fun `pair screen returns to scanning after a successful pairing`() = runTest(dispatcher) {
        val vm = PairViewModel { PairingResult.Paired("Lobby phone 1", "https://x.example") }

        vm.onQr("code")
        runCurrent()

        assertEquals(PairUiState.Scanning, vm.state.value)
    }

    // --- Settings ---

    private val synced = DoorListSyncResult.Synced(1, 2, Instant.EPOCH)

    private fun settings(
        summary: UploadSummary,
        syncCalls: MutableList<Unit>,
        pairing: MutableStateFlow<PairingState> = MutableStateFlow(PairingState.Paired("Lobby phone 1", "https://x.example")),
    ) = SettingsViewModel(
        pairing,
        MutableStateFlow(0),
        SettingsActions(upload = { summary }, syncDoorList = { syncCalls += Unit; synced }, unpair = {}),
        appVersion = "1.0",
    )

    @Test
    fun `upload now refreshes the door list after the upload`() = runTest(dispatcher) {
        val syncCalls = mutableListOf<Unit>()
        val summary = UploadSummary(2, 0, 0, 0)
        val vm = settings(summary, syncCalls)
        backgroundScope.launch { vm.state.collect {} }

        vm.uploadNow()
        runCurrent()

        assertEquals(SettingsMessage.Uploaded(summary, synced), vm.state.value.message)
        assertEquals(1, syncCalls.size)
    }

    @Test
    fun `upload now skips the door list when the server dropped this phone`() = runTest(dispatcher) {
        val syncCalls = mutableListOf<Unit>()
        val summary = UploadSummary(0, 0, 0, 3, UploadFailure.UNAUTHORIZED)
        val vm = settings(summary, syncCalls)
        backgroundScope.launch { vm.state.collect {} }

        vm.uploadNow()
        runCurrent()

        assertEquals(SettingsMessage.Uploaded(summary, null), vm.state.value.message)
        assertEquals(0, syncCalls.size)
        assertNull((vm.state.value.message as SettingsMessage.Uploaded).doorList)
    }

    @Test
    fun `settings shows the device's venue, follows a reassignment, and has none for all venues`() = runTest(dispatcher) {
        val pairing = MutableStateFlow<PairingState>(PairingState.Paired("Lobby phone 1", "https://x.example", "Studio Two"))
        val vm = settings(UploadSummary(0, 0, 0, 0), mutableListOf(), pairing)
        backgroundScope.launch { vm.state.collect {} }
        runCurrent()
        assertEquals("Studio Two", vm.state.value.venueName)

        pairing.value = PairingState.Paired("Lobby phone 1", "https://x.example", null)
        runCurrent()

        assertNull(vm.state.value.venueName)
    }
}
