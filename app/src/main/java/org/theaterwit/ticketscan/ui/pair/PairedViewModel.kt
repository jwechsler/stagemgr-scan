package org.theaterwit.ticketscan.ui.pair

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.theaterwit.ticketscan.pairing.PairingState
import org.theaterwit.ticketscan.sync.DoorListSyncResult

/** Where the first door list download after pairing has got to. */
sealed interface FirstDoorList {
    data object Loading : FirstDoorList

    data class Ready(val ticketCount: Int) : FirstDoorList

    /** The download failed; the background worker keeps retrying it. */
    data object Failed : FirstDoorList
}

/** What the Paired confirmation shows. Names are empty only in the moment the phone unpairs. */
data class PairedUiState(
    val deviceName: String,
    val server: String,
    val doorList: FirstDoorList,
)

/**
 * The Paired confirmation's state: who the phone now is, and the first door list download.
 * It starts no download of its own: pairing already queues one (see AppContainer.start), and
 * [latestSync] reports how it went.
 */
class PairedViewModel(
    pairingState: StateFlow<PairingState>,
    latestSync: StateFlow<DoorListSyncResult?>,
) : ViewModel() {
    val state: StateFlow<PairedUiState> = combine(pairingState, latestSync, ::present)
        .stateIn(viewModelScope, SharingStarted.Eagerly, present(pairingState.value, latestSync.value))

    companion object {
        fun present(pairing: PairingState, sync: DoorListSyncResult?): PairedUiState {
            val paired = pairing as? PairingState.Paired
            return PairedUiState(
                deviceName = paired?.deviceName.orEmpty(),
                server = paired?.server.orEmpty(),
                doorList = doorList(sync),
            )
        }

        fun doorList(sync: DoorListSyncResult?): FirstDoorList = when (sync) {
            null -> FirstDoorList.Loading
            is DoorListSyncResult.Synced -> FirstDoorList.Ready(sync.ticketCount)
            // Unauthorized clears the pairing, which leaves this screen for Pair on its own.
            DoorListSyncResult.Unauthorized, DoorListSyncResult.Unreachable, is DoorListSyncResult.Failed ->
                FirstDoorList.Failed
        }
    }
}
