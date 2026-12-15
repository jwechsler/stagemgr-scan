package org.theaterwit.stagemgrscan.fakes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import org.theaterwit.stagemgrscan.api.ApiResult
import org.theaterwit.stagemgrscan.api.BatchItemResult
import org.theaterwit.stagemgrscan.api.DoorList
import org.theaterwit.stagemgrscan.api.PairingResponse
import org.theaterwit.stagemgrscan.api.ScanOutcome
import org.theaterwit.stagemgrscan.api.ScanRequest
import org.theaterwit.stagemgrscan.api.ScannerClient
import org.theaterwit.stagemgrscan.api.StatusResponse
import org.theaterwit.stagemgrscan.pairing.PairingState
import org.theaterwit.stagemgrscan.pairing.KeyValueStorage
import org.theaterwit.stagemgrscan.pairing.PairingStore
import org.theaterwit.stagemgrscan.pairing.StoredPairing
import org.theaterwit.stagemgrscan.pairing.TokenCipher
import org.theaterwit.stagemgrscan.pairing.TokenCipherException
import org.theaterwit.stagemgrscan.scan.EntryStatus
import org.theaterwit.stagemgrscan.scan.OfflineDoorList
import org.theaterwit.stagemgrscan.scan.VerdictKind
import org.theaterwit.stagemgrscan.store.DataRetention
import org.theaterwit.stagemgrscan.store.DoorListRepository
import org.theaterwit.stagemgrscan.store.ScanRecord
import org.theaterwit.stagemgrscan.store.ScanRepository
import org.theaterwit.stagemgrscan.store.StoredDoorList
import org.theaterwit.stagemgrscan.store.UploadState
import org.theaterwit.stagemgrscan.sync.UploadScheduler
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

/** A scanner API whose answers the test sets; records what was sent. */
class FakeScannerClient : ScannerClient {
    var pairAnswer: ApiResult<PairingResponse> = ApiResult.Malformed("unset")
    var scanAnswer: ApiResult<ScanOutcome> = ApiResult.Malformed("unset")
    var batchAnswer: (List<ScanRequest>) -> ApiResult<List<BatchItemResult>> = { ApiResult.Malformed("unset") }
    var doorListAnswer: ApiResult<DoorList> = ApiResult.Malformed("unset")
    val scansSent = mutableListOf<ScanRequest>()
    val batchesSent = mutableListOf<List<ScanRequest>>()
    var pairCalls = 0
    var doorListCalls = 0

    override suspend fun pair(serverBaseUrl: String, pairingToken: String): ApiResult<PairingResponse> {
        pairCalls++
        return pairAnswer
    }

    override suspend fun status(): ApiResult<StatusResponse> = ApiResult.Malformed("unset")

    override suspend fun scan(ticketToken: String, clientScanId: String, scannedAt: OffsetDateTime): ApiResult<ScanOutcome> {
        scansSent += ScanRequest(ticketToken, clientScanId, scannedAt.toString())
        return scanAnswer
    }

    override suspend fun uploadBatch(items: List<ScanRequest>): ApiResult<List<BatchItemResult>> {
        batchesSent += items
        return batchAnswer(items)
    }

    override suspend fun doorList(): ApiResult<DoorList> {
        doorListCalls++
        return doorListAnswer
    }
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

    override fun updateVenue(venueName: String?) {
        val current = pairing ?: return
        save(current.copy(venueName = venueName))
    }

    override fun clear() {
        pairing = null
        mutableState.value = PairingState.NotPaired
    }

    private fun stateOf(p: StoredPairing?): PairingState =
        if (p == null) PairingState.NotPaired else PairingState.Paired(p.deviceName, p.serverBaseUrl, p.venueName)
}

class InMemoryDoorListRepository(var stored: StoredDoorList? = null) : DoorListRepository {
    private val syncedAt = MutableStateFlow(stored?.meta?.syncedAt)
    override val lastSyncedAt: Flow<Instant?> = syncedAt
    private val storedPretendTime = MutableStateFlow(stored?.doorList?.pretendTime)
    override val pretendTime: Flow<OffsetDateTime?> = storedPretendTime

    override suspend fun replace(list: StoredDoorList) {
        stored = list
        syncedAt.value = list.meta.syncedAt
        storedPretendTime.value = list.doorList.pretendTime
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
        val current = stored ?: return
        if (DataRetention.isDoorListStale(current.meta.date, current.doorList.pretendTime != null, today)) deleteAll()
    }

    override suspend fun deleteAll() {
        stored = null
        syncedAt.value = null
        storedPretendTime.value = null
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

/** A clock the test moves by hand. */
class MutableClock(var now: Instant, private val zone: ZoneId) : Clock() {
    override fun getZone(): ZoneId = zone

    override fun withZone(zone: ZoneId): Clock = MutableClock(now, zone)

    override fun instant(): Instant = now

    fun advance(by: Duration) {
        now = now.plus(by)
    }
}

/** SharedPreferences stand-in: a plain map. */
class InMemoryKeyValueStorage : KeyValueStorage {
    val values = mutableMapOf<String, Any>()

    override fun getString(key: String): String? = values[key] as? String

    override fun getLong(key: String): Long? = values[key] as? Long

    override fun putAll(values: Map<String, Any?>) {
        values.forEach { (key, value) -> if (value == null) this.values.remove(key) else this.values[key] = value }
    }

    override fun clear() {
        values.clear()
    }
}

/** Reversible stand-in for the Keystore cipher; [failDecrypt] simulates a lost key. */
class FakeTokenCipher : TokenCipher {
    var failDecrypt = false
    var encryptCalls = 0
    var decryptCalls = 0

    override fun encrypt(plainText: String): String {
        encryptCalls++
        return PREFIX + plainText.reversed()
    }

    override fun decrypt(cipherText: String): String {
        decryptCalls++
        if (failDecrypt || !cipherText.startsWith(PREFIX)) throw TokenCipherException("cannot decrypt")
        return cipherText.removePrefix(PREFIX).reversed()
    }

    private companion object {
        const val PREFIX = "enc:"
    }
}
