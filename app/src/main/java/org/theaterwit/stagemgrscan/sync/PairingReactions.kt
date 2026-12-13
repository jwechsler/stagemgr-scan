package org.theaterwit.stagemgrscan.sync

import android.database.SQLException
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import org.theaterwit.stagemgrscan.pairing.PairingState
import org.theaterwit.stagemgrscan.store.DoorListRepository

/**
 * What the app does whenever the phone becomes paired or unpaired, for the life of the app.
 *
 * Paired: download the list now and keep it fresh. Unpaired: stop refreshing and delete the
 * stored door list (it holds patron names). This is the one place an unpaired phone loses its
 * door list, whoever cleared the pairing: the usher in Settings, or a 401 seen by a scan, an
 * upload or a door list sync (each calls PairingStore.clear). It also runs at [start] when the
 * phone is not paired, which sweeps up a list left by a pairing lost while the app was not
 * running. Queued scans are kept so they upload after the phone is paired again.
 */
class PairingReactions(
    private val pairingState: StateFlow<PairingState>,
    private val doorLists: DoorListRepository,
    private val doorListSync: DoorListSync,
    private val scheduler: UploadScheduler,
    private val scope: CoroutineScope,
) {
    fun start(): Job = scope.launch {
        pairingState.distinctUntilChangedBy { it is PairingState.Paired }.collect { state ->
            // Before any new download is requested, so the Paired screen only sees this pairing's.
            doorListSync.forgetLatestResult()
            if (state is PairingState.Paired) {
                scheduler.startPeriodicRefresh()
                scheduler.requestUpload()
            } else {
                scheduler.stopPeriodicRefresh()
                forgetDoorList()
            }
        }
    }

    private suspend fun forgetDoorList() {
        try {
            doorLists.deleteAll()
        } catch (e: SQLException) {
            Log.e(LOG_TAG, "Could not delete the door list after unpairing", e)
        }
    }

    private companion object {
        const val LOG_TAG = "StagemgrScan"
    }
}
