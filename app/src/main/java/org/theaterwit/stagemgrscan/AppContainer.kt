package org.theaterwit.stagemgrscan

import android.content.Context
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import org.theaterwit.stagemgrscan.api.ScannerApi
import org.theaterwit.stagemgrscan.net.AndroidConnectivityMonitor
import org.theaterwit.stagemgrscan.net.ConnectivityMonitor
import org.theaterwit.stagemgrscan.pairing.EncryptedPairingStore
import org.theaterwit.stagemgrscan.pairing.KeystoreTokenCipher
import org.theaterwit.stagemgrscan.pairing.PairingService
import org.theaterwit.stagemgrscan.pairing.PairingState
import org.theaterwit.stagemgrscan.pairing.PairingStore
import org.theaterwit.stagemgrscan.pairing.SharedPreferencesStorage
import org.theaterwit.stagemgrscan.scan.ScanService
import org.theaterwit.stagemgrscan.store.DataRetention
import org.theaterwit.stagemgrscan.store.DoorListRepository
import org.theaterwit.stagemgrscan.store.ScanRecord
import org.theaterwit.stagemgrscan.store.ScanRepository
import org.theaterwit.stagemgrscan.store.db.RoomDoorListRepository
import org.theaterwit.stagemgrscan.store.db.RoomScanRepository
import org.theaterwit.stagemgrscan.store.db.StagemgrScanDatabase
import org.theaterwit.stagemgrscan.sync.BackgroundSync
import org.theaterwit.stagemgrscan.sync.DoorListSync
import org.theaterwit.stagemgrscan.sync.PairingReactions
import org.theaterwit.stagemgrscan.sync.QueueUploader
import org.theaterwit.stagemgrscan.sync.UploadScheduler
import org.theaterwit.stagemgrscan.sync.WorkManagerUploadScheduler
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * Builds and holds the app's long-lived objects, by hand (no DI framework). One instance,
 * created by [StagemgrScanApplication]; screens reach it through the application.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val clock: Clock = Clock.systemDefaultZone()

    /** Work that outlives any screen (purging, reacting to pairing changes: see [PairingReactions]). */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val pairingStore: PairingStore = EncryptedPairingStore(
        SharedPreferencesStorage(appContext.getSharedPreferences(PAIRING_PREFS, Context.MODE_PRIVATE)),
        KeystoreTokenCipher(),
    )

    private val api = ScannerApi(
        baseUrl = { pairingStore.current()?.serverBaseUrl },
        deviceToken = { pairingStore.current()?.deviceToken },
    )

    private val database: StagemgrScanDatabase by lazy { StagemgrScanDatabase.open(appContext) }
    private val doorListRepository: DoorListRepository by lazy { RoomDoorListRepository(database.doorListDao()) }
    private val scanRepository: ScanRepository by lazy { RoomScanRepository(database.scanDao()) }
    private val retention: DataRetention by lazy { DataRetention(doorListRepository, scanRepository, clock.zone) }

    val connectivity: ConnectivityMonitor by lazy { AndroidConnectivityMonitor(appContext) }

    val scheduler: UploadScheduler by lazy { WorkManagerUploadScheduler(WorkManager.getInstance(appContext)) }

    val pairingService: PairingService by lazy { PairingService(api, pairingStore) }

    val scanService: ScanService by lazy {
        ScanService(
            api,
            pairingStore,
            doorListRepository,
            scanRepository,
            scheduler,
            clock,
            isOnline = { connectivity.isOnline.value },
        )
    }

    val doorListSync: DoorListSync by lazy { DoorListSync(api, pairingStore, doorListRepository, retention, clock) }

    val queueUploader: QueueUploader by lazy {
        QueueUploader(api, pairingStore, scanRepository, doorListRepository, clock)
    }

    val backgroundSync: BackgroundSync by lazy { BackgroundSync(pairingStore, queueUploader, doorListSync) }

    val pairingState: StateFlow<PairingState> get() = pairingStore.state

    val queuedScanCount: Flow<Int> get() = scanRepository.queuedCount

    val lastDoorListSync: Flow<Instant?> get() = doorListRepository.lastSyncedAt

    val doorListPretendTime: Flow<OffsetDateTime?> get() = doorListRepository.pretendTime

    fun recentScans(limit: Int = ScanRepository.RECENT_SCANS_LIMIT): Flow<List<ScanRecord>> = scanRepository.recent(limit)

    /** Called once from [StagemgrScanApplication.onCreate]. */
    fun start() {
        appScope.launch { retention.purgeOld(LocalDate.now(clock)) }
        PairingReactions(pairingStore.state, doorListRepository, doorListSync, scheduler, appScope).start()
    }

    private companion object {
        const val PAIRING_PREFS = "pairing"
    }
}
