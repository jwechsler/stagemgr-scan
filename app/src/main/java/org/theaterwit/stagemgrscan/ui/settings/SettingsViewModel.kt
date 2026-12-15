package org.theaterwit.stagemgrscan.ui.settings

import android.database.SQLException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.theaterwit.stagemgrscan.pairing.PairingState
import org.theaterwit.stagemgrscan.sync.DoorListSyncResult
import org.theaterwit.stagemgrscan.sync.UploadFailure
import org.theaterwit.stagemgrscan.sync.UploadSummary

/** The outcome of the last button pressed, for the line under the buttons. */
sealed interface SettingsMessage {
    /** "Upload now": the upload and, unless the server dropped this phone, the door list refresh after it. */
    data class Uploaded(val summary: UploadSummary, val doorList: DoorListSyncResult?) : SettingsMessage

    data class DoorListRefreshed(val result: DoorListSyncResult) : SettingsMessage

    /** The phone's own storage failed. */
    data object Failed : SettingsMessage
}

data class SettingsUiState(
    val server: String? = null,
    val deviceName: String? = null,
    /** The venue this device is assigned to; null when it covers all venues. */
    val venueName: String? = null,
    val appVersion: String = "",
    val queuedScanCount: Int = 0,
    val isBusy: Boolean = false,
    val message: SettingsMessage? = null,
    val isConfirmingUnpair: Boolean = false,
)

/** What Settings can do, taken from the app container. */
data class SettingsActions(
    val upload: suspend () -> UploadSummary,
    val syncDoorList: suspend () -> DoorListSyncResult,
    /** Clears the pairing; the container then deletes the door list and navigation shows Pair. */
    val unpair: () -> Unit,
)

private data class LocalState(
    val isBusy: Boolean = false,
    val message: SettingsMessage? = null,
    val isConfirmingUnpair: Boolean = false,
)

class SettingsViewModel(
    pairingState: Flow<PairingState>,
    queuedScanCount: Flow<Int>,
    private val actions: SettingsActions,
    appVersion: String,
) : ViewModel() {
    private val local = MutableStateFlow(LocalState())

    val state: StateFlow<SettingsUiState> = combine(pairingState, queuedScanCount, local) { pairing, queued, local ->
        val paired = pairing as? PairingState.Paired
        SettingsUiState(
            server = paired?.server,
            deviceName = paired?.deviceName,
            venueName = paired?.venueName,
            appVersion = appVersion,
            queuedScanCount = queued,
            isBusy = local.isBusy,
            message = local.message,
            isConfirmingUnpair = local.isConfirmingUnpair,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsUiState(appVersion = appVersion))

    fun uploadNow() = runBusy {
        val summary = actions.upload()
        val doorList = if (summary.failure == UploadFailure.UNAUTHORIZED) null else actions.syncDoorList()
        SettingsMessage.Uploaded(summary, doorList)
    }

    fun refreshDoorList() = runBusy { SettingsMessage.DoorListRefreshed(actions.syncDoorList()) }

    fun requestUnpair() {
        local.update { it.copy(isConfirmingUnpair = true) }
    }

    fun cancelUnpair() {
        local.update { it.copy(isConfirmingUnpair = false) }
    }

    fun confirmUnpair() {
        local.value = LocalState()
        actions.unpair()
    }

    private fun runBusy(work: suspend () -> SettingsMessage) {
        if (local.value.isBusy) return
        local.update { it.copy(isBusy = true, message = null) }
        viewModelScope.launch {
            val message = try {
                work()
            } catch (e: SQLException) {
                Log.e(LOG_TAG, "Settings action failed on the phone's storage", e)
                SettingsMessage.Failed
            }
            local.update { it.copy(isBusy = false, message = message) }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val LOG_TAG = "StagemgrScan"
    }
}
