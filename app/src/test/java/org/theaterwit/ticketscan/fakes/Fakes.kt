package org.theaterwit.ticketscan.fakes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import org.theaterwit.ticketscan.api.ApiResult
import org.theaterwit.ticketscan.api.BatchItemResult
import org.theaterwit.ticketscan.api.DoorList
import org.theaterwit.ticketscan.api.PairingResponse
import org.theaterwit.ticketscan.api.ScanOutcome
import org.theaterwit.ticketscan.api.ScanRequest
import org.theaterwit.ticketscan.api.ScannerClient
import org.theaterwit.ticketscan.api.StatusResponse
import org.theaterwit.ticketscan.pairing.PairingState
import org.theaterwit.ticketscan.pairing.PairingStore
import org.theaterwit.ticketscan.pairing.StoredPairing
import org.theaterwit.ticketscan.scan.EntryStatus
import org.theaterwit.ticketscan.scan.OfflineDoorList
import org.theaterwit.ticketscan.scan.VerdictKind
import org.theaterwit.ticketscan.store.DoorListRepository
import org.theaterwit.ticketscan.store.ScanRecord
import org.theaterwit.ticketscan.store.ScanRepository
import org.theaterwit.ticketscan.store.StoredDoorList
import org.theaterwit.ticketscan.store.UploadState
import org.theaterwit.ticketscan.sync.UploadScheduler
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

/** A scanner API whose answers the test sets; records what was sent. */
class FakeScannerClient : ScannerClient {
    var pairAnswer: ApiResult<PairingResponse> = ApiResult.Malformed("unset")
    var scanAnswer: ApiResult<ScanOutcome> = ApiResult.Malformed("unset")
    var batchAnswer: (List<ScanRequest>) -> ApiResult<List<BatchItemResult>> = { ApiResult.Malformed("unset") }
    var doorListAnswer: ApiResult<DoorList> = ApiResult.Malformed("unset")
    val scansSent = mutableListOf<ScanRequest>()
    val batchesSent = mutableListOf<List<ScanRequest>>()

    override suspend fun pair(serverBaseUrl: String, pairingToken: String) = pairAnswer

    override suspend fun status(): ApiResult<StatusResponse> = ApiResult.Malformed("unset")

    override suspend fun scan(ticketToken: String, clientScanId: String, scannedAt: OffsetDateTime): ApiResult<ScanOutcome> {
        scansSent += ScanRequest(ticketToken, clientScanId, scannedAt.toString())
        return scanAnswer
    }

    override suspend fun uploadBatch(items: List<ScanRequest>): ApiResult<List<BatchItemResult>> {
        batchesSent += items
        return batchAnswer(items)
    }

    override suspend fun doorList() = doorListAnswer
}

class InMemoryPairingStore(initial: StoredPairing? = null) : PairingStore {
    private var pairing: StoredPairing? = initial
    private val mutableState = MutableStateFlow(stateOf(initial))
    override val state: StateFlow<PairingState> = mutableState

    override fun current() = pairing

    override fun save(pairing: StoredPairing) {
        this.pairing = pairing
        mutableState.value = stateOf(pairing)
    }

    override fun clear() {
        pairing = null
        mutableState.value = PairingState.NotPaired
    }

    private fun stateOf(p: StoredPairing?): PairingState =
        if (p == null) PairingState.NotPaired else PairingState.Paired(p.deviceName, p.serverBaseUrl)
}

class InMemoryDoorListRepository(var stored: StoredDoorList? = null) : DoorListRepository {
    private val syncedAt = MutableStateFlow(stored?.meta?.syncedAt)
    override val lastSyncedAt: Flow<Instant?> = syncedAt

    override suspend fun replace(list: StoredDoorList) {
        stored = list
        syncedAt.value = list.meta.syncedAt
    }

    override suspend fun load(): OfflineDoorList? = stored?.doorList

    override suspend fun markUsed(tokenDigest: String) {
        val current = stored ?: return
        val entries = current.doorList.entries.map {
            if (it.tokenDigest == tokenDigest) it.copy(status = EntryStatus.USED) else it
        }
        stored = current.copy(doorList = current.doorList.copy(entries = entries))
    }

    override suspend fun purgeOld(today: LocalDate) {
        if (stored?.meta?.date?.isBefore(today) == true) {
            stored = null
            syncedAt.value = null
        }
    }

    override suspend fun deleteAll() {
        stored = null
        syncedAt.value = null
    }
}

class InMemoryScanRepository : ScanRepository {
    private val rows = MutableStateFlow<List<ScanRecord>>(emptyList())
    val all: List<ScanRecord> get() = rows.value

    override val queuedCount: Flow<Int> = rows.map { list -> list.count { it.uploadState == UploadState.QUEUED } }

    override fun recent(limit: Int) = rows.map { list -> list.sortedByDescending { it.scannedAt }.take(limit) }

    override suspend fun add(record: ScanRecord) {
        rows.value = rows.value + record
    }

    override suspend fun oldestQueued(limit: Int) =
        rows.value.filter { it.uploadState == UploadState.QUEUED }.sortedBy { it.scannedAt }.take(limit)

    override suspend fun queuedCountNow() = rows.value.count { it.uploadState == UploadState.QUEUED }

    override suspend fun markUploaded(clientScanId: String, serverResult: String, serverMessage: String?, isConflict: Boolean) =
        update(clientScanId) {
            it.copy(uploadState = UploadState.UPLOADED, serverResult = serverResult, serverMessage = serverMessage, isConflict = isConflict, ticketToken = null)
        }

    override suspend fun markRefused(clientScanId: String, serverMessage: String?) =
        update(clientScanId) { it.copy(uploadState = UploadState.REFUSED, serverMessage = serverMessage, ticketToken = null) }

    override suspend fun offlineAdmittedDigests() =
        rows.value.filter { it.wasOffline && it.verdictKind == VerdictKind.ADMITTED }.map { it.tokenDigest }.toSet()

    override suspend fun purgeBefore(cutoff: Instant) {
        rows.value = rows.value.filter { it.scannedAt >= cutoff || it.uploadState == UploadState.QUEUED }
    }

    private fun update(id: String, change: (ScanRecord) -> ScanRecord) {
        rows.value = rows.value.map { if (it.clientScanId == id) change(it) else it }
    }
}

class RecordingScheduler : UploadScheduler {
    var uploadRequests = 0
    var periodicRunning = false

    override fun requestUpload() {
        uploadRequests++
    }

    override fun startPeriodicRefresh() {
        periodicRunning = true
    }

    override fun stopPeriodicRefresh() {
        periodicRunning = false
    }
}
