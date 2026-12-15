package org.theaterwit.stagemgrscan.ui.pair

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.theaterwit.stagemgrscan.pairing.PairingState
import org.theaterwit.stagemgrscan.sync.DoorListSyncResult
import org.theaterwit.stagemgrscan.ui.common.DisplayTime
import java.time.OffsetDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Where the first door list download after pairing has got to. */
sealed interface FirstDoorList {
    data object Loading : FirstDoorList

    data class Ready(val ticketCount: Int) : FirstDoorList

    /** The download failed or has not come in time; the background worker keeps retrying it. */
    data object Failed : FirstDoorList
}

/** What the Paired confirmation shows. Names are empty only in the moment the phone unpairs. */
data class PairedUiState(
    val deviceName: String,
    val server: String,
    val doorList: FirstDoorList,
    /** The venue this device is assigned to; null when it covers all venues (no line is shown). */
    val venueName: String? = null,
    /** "Wed Feb 17, 1:00 PM" when the stored door list has a development pretend time; else null. */
    val testClock: String? = null,
)

/**
 * The Paired confirmation's state: who the phone now is, and the first door list download.
 * It starts no download of its own: pairing already queues one (see PairingReactions), and
 * [latestSync] reports how it went. The background run skips the download when the phone is
 * offline or the queue upload failed, so with no result the line turns to the failure message
 * once the phone is offline or [DOOR_LIST_WAIT] has passed; a result arriving later replaces it.
 */
class PairedViewModel(
    pairingState: StateFlow<PairingState>,
    latestSync: StateFlow<DoorListSyncResult?>,
    isOnline: StateFlow<Boolean>,
    /** The stored door list's pretend time (development servers only). */
    doorListPretendTime: Flow<OffsetDateTime?> = flowOf(null),
) : ViewModel() {
    private val hasWaitedTooLong = MutableStateFlow(false)

    val state: StateFlow<PairedUiState> =
        combine(pairingState, latestSync, isOnline, hasWaitedTooLong, doorListPretendTime, ::present)
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                present(pairingState.value, latestSync.value, isOnline.value, hasWaitedTooLong.value, null),
            )

    init {
        viewModelScope.launch {
            delay(DOOR_LIST_WAIT)
            hasWaitedTooLong.value = true
        }
    }

    companion object {
        /** How long the screen says it is getting the door list before saying it could not. */
        val DOOR_LIST_WAIT: Duration = 10.seconds

        fun present(
            pairing: PairingState,
            sync: DoorListSyncResult?,
            isOnline: Boolean,
            hasWaitedTooLong: Boolean,
            pretendTime: OffsetDateTime? = null,
        ): PairedUiState {
            val paired = pairing as? PairingState.Paired
            return PairedUiState(
                deviceName = paired?.deviceName.orEmpty(),
                server = paired?.server.orEmpty(),
                venueName = paired?.venueName,
                doorList = doorList(sync, isOnline, hasWaitedTooLong),
                testClock = pretendTime?.let(DisplayTime::testClock),
            )
        }

        fun doorList(sync: DoorListSyncResult?, isOnline: Boolean, hasWaitedTooLong: Boolean): FirstDoorList = when (sync) {
            null -> if (isOnline && !hasWaitedTooLong) FirstDoorList.Loading else FirstDoorList.Failed
            is DoorListSyncResult.Synced -> FirstDoorList.Ready(sync.ticketCount)
            // Unauthorized clears the pairing, which leaves this screen for Pair on its own.
            DoorListSyncResult.Unauthorized, DoorListSyncResult.Unreachable, is DoorListSyncResult.Failed ->
                FirstDoorList.Failed
        }
    }
}
