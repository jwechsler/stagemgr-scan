package org.theaterwit.stagemgrscan.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.theaterwit.stagemgrscan.api.ApiResult
import org.theaterwit.stagemgrscan.api.DoorList
import org.theaterwit.stagemgrscan.api.ScannerClient
import org.theaterwit.stagemgrscan.api.WireTime
import org.theaterwit.stagemgrscan.pairing.DeviceVenue
import org.theaterwit.stagemgrscan.pairing.PairingStore
import org.theaterwit.stagemgrscan.scan.OfflineDoorList
import org.theaterwit.stagemgrscan.store.DataRetention
import org.theaterwit.stagemgrscan.store.DoorListMeta
import org.theaterwit.stagemgrscan.store.DoorListRepository
import org.theaterwit.stagemgrscan.store.StoredDoorList
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** What a door list download came to. [Failed.message] is written for an usher. */
sealed interface DoorListSyncResult {
    data class Synced(val performanceCount: Int, val ticketCount: Int, val syncedAt: Instant) : DoorListSyncResult

    /** The server no longer knows this phone; the pairing has been cleared. */
    data object Unauthorized : DoorListSyncResult

    data object Unreachable : DoorListSyncResult

    /** The server answered but gave no usable list. [isRetryable] for a busy or failing server. */
    data class Failed(val message: String, val isRetryable: Boolean) : DoorListSyncResult
}

/**
 * Downloads today's door list, replaces the stored one, and purges anything older than today.
 * Each download also brings the device's venue up to date (see [PairingStore.updateVenue]).
 */
class DoorListSync(
    private val client: ScannerClient,
    private val pairing: PairingStore,
    private val doorLists: DoorListRepository,
    private val retention: DataRetention,
    private val clock: Clock,
) {
    private val mutableLatestResult = MutableStateFlow<DoorListSyncResult?>(null)

    /**
     * The result of the last download since [forgetLatestResult], whoever ran it (the background
     * worker or Settings); null until one finishes. The Paired screen watches it for the first sync.
     */
    val latestResult: StateFlow<DoorListSyncResult?> = mutableLatestResult.asStateFlow()

    /** Called whenever the pairing changes, so a result from an earlier pairing is never shown. */
    fun forgetLatestResult() {
        mutableLatestResult.value = null
    }

    suspend fun sync(): DoorListSyncResult = download().also { mutableLatestResult.value = it }

    private suspend fun download(): DoorListSyncResult = when (val answer = client.doorList()) {
        is ApiResult.Success -> store(answer.value)
        is ApiResult.Unauthorized -> {
            pairing.clear()
            DoorListSyncResult.Unauthorized
        }
        is ApiResult.Unreachable -> DoorListSyncResult.Unreachable
        is ApiResult.RateLimited -> failed(answer.message, isRetryable = true)
        is ApiResult.ServerRejected -> failed(answer.message, isRetryable = answer.status >= SERVER_ERROR_FLOOR)
        is ApiResult.Malformed -> failed(null, isRetryable = false)
    }

    private suspend fun store(wire: DoorList): DoorListSyncResult {
        val date = try {
            LocalDate.parse(wire.date)
        } catch (_: DateTimeParseException) {
            return failed(null, isRetryable = false)
        }
        val syncedAt = clock.instant()
        val meta = DoorListMeta(date = date, generatedAt = WireTime.parseOrNull(wire.generatedAt), syncedAt = syncedAt)
        doorLists.replace(StoredDoorList(meta, OfflineDoorList.fromWire(wire)))
        // The list was built for the venue it names, so the venue shown changes with the list.
        pairing.updateVenue(DeviceVenue.fromWire(wire.venue))
        retention.purgeOld(LocalDate.now(clock))
        return DoorListSyncResult.Synced(wire.performances.size, wire.tickets.size, syncedAt)
    }

    private fun failed(message: String?, isRetryable: Boolean): DoorListSyncResult =
        DoorListSyncResult.Failed(message?.takeIf { it.isNotBlank() } ?: MESSAGE_FAILED, isRetryable)

    companion object {
        /** How often the door list is refreshed (and the queue swept) while paired. WorkManager's minimum. */
        val REFRESH_INTERVAL: Duration = Duration.ofMinutes(15)

        const val MESSAGE_FAILED = "The door list could not be downloaded. It will be tried again."
        private const val SERVER_ERROR_FLOOR = 500
    }
}
