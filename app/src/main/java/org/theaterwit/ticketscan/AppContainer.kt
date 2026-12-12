package org.theaterwit.ticketscan

import android.content.Context
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import org.theaterwit.ticketscan.api.ScannerApi
import org.theaterwit.ticketscan.net.AndroidConnectivityMonitor
import org.theaterwit.ticketscan.net.ConnectivityMonitor
import org.theaterwit.ticketscan.pairing.EncryptedPairingStore
import org.theaterwit.ticketscan.pairing.KeystoreTokenCipher
import org.theaterwit.ticketscan.pairing.PairingService
import org.theaterwit.ticketscan.pairing.PairingState
import org.theaterwit.ticketscan.pairing.PairingStore
import org.theaterwit.ticketscan.pairing.SharedPreferencesStorage
import org.theaterwit.ticketscan.scan.ScanService
import org.theaterwit.ticketscan.store.DataRetention
import org.theaterwit.ticketscan.store.DoorListRepository
import org.theaterwit.ticketscan.store.ScanRecord
import org.theaterwit.ticketscan.store.ScanRepository
import org.theaterwit.ticketscan.store.db.RoomDoorListRepository
import org.theaterwit.ticketscan.store.db.RoomScanRepository
import org.theaterwit.ticketscan.store.db.TicketScanDatabase
import org.theaterwit.ticketscan.sync.BackgroundSync
import org.theaterwit.ticketscan.sync.DoorListSync
import org.theaterwit.ticketscan.sync.PairingReactions
import org.theaterwit.ticketscan.sync.QueueUploader
import org.theaterwit.ticketscan.sync.UploadScheduler
import org.theaterwit.ticketscan.sync.WorkManagerUploadScheduler
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * Builds and holds the app's long-lived objects, by hand (no DI framework). One instance,
 * created by [TicketScanApplication]; screens reach it through the application.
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

    private val database: TicketScanDatabase by lazy { TicketScanDatabase.open(appContext) }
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

    /** Called once from [TicketScanApplication.onCreate]. */
    fun start() {
        appScope.launch { retention.purgeOld(LocalDate.now(clock)) }
        PairingReactions(pairingStore.state, doorListRepository, doorListSync, scheduler, appScope).start()
    }

    private companion object {
        const val PAIRING_PREFS = "pairing"
    }
}
