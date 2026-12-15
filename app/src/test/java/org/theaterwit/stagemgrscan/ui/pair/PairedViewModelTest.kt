package org.theaterwit.stagemgrscan.ui.pair

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.theaterwit.stagemgrscan.pairing.PairingState
import org.theaterwit.stagemgrscan.sync.DoorListSyncResult
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class PairedViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val paired = PairingState.Paired("Lobby phone 1", "https://tickets.example.org")
    private val pairing = MutableStateFlow<PairingState>(paired)
    private val latest = MutableStateFlow<DoorListSyncResult?>(null)
    private val online = MutableStateFlow(true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun synced(tickets: Int) = DoorListSyncResult.Synced(performanceCount = 1, ticketCount = tickets, syncedAt = Instant.EPOCH)

    // --- The view model over time ---

    @Test
    fun `no result while online is Loading`() = runTest(dispatcher) {
        val vm = PairedViewModel(pairing, latest, online)
        runCurrent()

        assertEquals(FirstDoorList.Loading, vm.state.value.doorList)
    }

    @Test
    fun `no result while offline is Failed`() = runTest(dispatcher) {
        online.value = false
        val vm = PairedViewModel(pairing, latest, online)
        runCurrent()

        assertEquals(FirstDoorList.Failed, vm.state.value.doorList)
    }

    @Test
    fun `going offline while waiting turns Loading into Failed`() = runTest(dispatcher) {
        val vm = PairedViewModel(pairing, latest, online)
        runCurrent()

        online.value = false
        runCurrent()

        assertEquals(FirstDoorList.Failed, vm.state.value.doorList)
    }

    @Test
    fun `no result while online is Loading until the wait runs out, then Failed`() = runTest(dispatcher) {
        val vm = PairedViewModel(pairing, latest, online)
        runCurrent()

        advanceTimeBy(PairedViewModel.DOOR_LIST_WAIT - 1.milliseconds)
        runCurrent()
        assertEquals(FirstDoorList.Loading, vm.state.value.doorList)

        advanceTimeBy(2.milliseconds)
        runCurrent()
        assertEquals(FirstDoorList.Failed, vm.state.value.doorList)
    }

    @Test
    fun `a result arriving after the wait ran out replaces Failed`() = runTest(dispatcher) {
        val vm = PairedViewModel(pairing, latest, online)
        advanceTimeBy(PairedViewModel.DOOR_LIST_WAIT + 1.milliseconds)
        runCurrent()
        assertEquals(FirstDoorList.Failed, vm.state.value.doorList)

        latest.value = synced(3)
        runCurrent()

        assertEquals(FirstDoorList.Ready(3), vm.state.value.doorList)
    }

    @Test
    fun `the screen shows the paired device name and server`() = runTest(dispatcher) {
        val vm = PairedViewModel(pairing, latest, online)
        runCurrent()

        assertEquals("Lobby phone 1", vm.state.value.deviceName)
        assertEquals("https://tickets.example.org", vm.state.value.server)
    }

    @Test
    fun `the paired screen shows the test clock only when the stored list has a pretend time`() = runTest(dispatcher) {
        val pretendTime = MutableStateFlow<OffsetDateTime?>(null)
        val vm = PairedViewModel(pairing, latest, online, pretendTime)
        runCurrent()
        assertNull(vm.state.value.testClock)

        latest.value = synced(3)
        pretendTime.value = OffsetDateTime.parse("2027-02-17T13:00:00-06:00")
        runCurrent()
        assertEquals(FirstDoorList.Ready(3), vm.state.value.doorList)
        assertEquals("Wed Feb 17, 1:00 PM", vm.state.value.testClock)
    }

    @Test
    fun `without a pretend time source there is no test clock`() = runTest(dispatcher) {
        latest.value = synced(3)
        val vm = PairedViewModel(pairing, latest, online)
        runCurrent()

        assertNull(vm.state.value.testClock)
    }

    // --- The pure rules ---

    @Test
    fun `a synced result is Ready with its ticket count, including 0 and 1`() {
        for (count in listOf(0, 1, 42)) {
            assertEquals(FirstDoorList.Ready(count), PairedViewModel.doorList(synced(count), isOnline = true, hasWaitedTooLong = false))
            assertEquals(FirstDoorList.Ready(count), PairedViewModel.doorList(synced(count), isOnline = false, hasWaitedTooLong = true))
        }
    }

    @Test
    fun `unreachable, failed and unauthorized results are Failed`() {
        val results = listOf(
            DoorListSyncResult.Unreachable,
            DoorListSyncResult.Failed("busy", isRetryable = true),
            DoorListSyncResult.Failed("bad", isRetryable = false),
            DoorListSyncResult.Unauthorized,
        )
        for (result in results) {
            assertEquals(FirstDoorList.Failed, PairedViewModel.doorList(result, isOnline = true, hasWaitedTooLong = false))
        }
    }

    @Test
    fun `no result is Loading only while online and inside the wait`() {
        assertEquals(FirstDoorList.Loading, PairedViewModel.doorList(null, isOnline = true, hasWaitedTooLong = false))
        assertEquals(FirstDoorList.Failed, PairedViewModel.doorList(null, isOnline = false, hasWaitedTooLong = false))
        assertEquals(FirstDoorList.Failed, PairedViewModel.doorList(null, isOnline = true, hasWaitedTooLong = true))
    }

    @Test
    fun `names are empty once the phone is not paired`() {
        val state = PairedViewModel.present(PairingState.NotPaired, null, isOnline = true, hasWaitedTooLong = false)

        assertEquals(PairedUiState("", "", FirstDoorList.Loading), state)
    }

    // --- The device's venue ---

    @Test
    fun `an assigned device shows its venue, and a reassignment replaces it`() = runTest(dispatcher) {
        pairing.value = paired.copy(venueName = "Studio Two")
        val vm = PairedViewModel(pairing, latest, online)
        runCurrent()
        assertEquals("Studio Two", vm.state.value.venueName)

        pairing.value = paired.copy(venueName = "Studio One")
        runCurrent()

        assertEquals("Studio One", vm.state.value.venueName)
    }

    @Test
    fun `a device covering all venues shows no venue line`() = runTest(dispatcher) {
        val vm = PairedViewModel(pairing, latest, online)
        runCurrent()

        assertNull(vm.state.value.venueName)
    }
}
