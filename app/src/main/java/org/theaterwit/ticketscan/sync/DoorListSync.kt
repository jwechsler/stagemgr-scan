package org.theaterwit.ticketscan.sync

import org.theaterwit.ticketscan.api.ApiResult
import org.theaterwit.ticketscan.api.DoorList
import org.theaterwit.ticketscan.api.ScannerClient
import org.theaterwit.ticketscan.api.WireTime
import org.theaterwit.ticketscan.pairing.PairingStore
import org.theaterwit.ticketscan.scan.OfflineDoorList
import org.theaterwit.ticketscan.store.DataRetention
import org.theaterwit.ticketscan.store.DoorListMeta
import org.theaterwit.ticketscan.store.DoorListRepository
import org.theaterwit.ticketscan.store.StoredDoorList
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

/** Downloads today's door list, replaces the stored one, and purges anything older than today. */
class DoorListSync(
    private val client: ScannerClient,
    private val pairing: PairingStore,
    private val doorLists: DoorListRepository,
    private val retention: DataRetention,
    private val clock: Clock,
) {
    suspend fun sync(): DoorListSyncResult = when (val answer = client.doorList()) {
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
