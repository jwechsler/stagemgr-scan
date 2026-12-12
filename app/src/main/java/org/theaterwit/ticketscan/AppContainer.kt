package org.theaterwit.ticketscan

import android.content.Context
import android.util.Log
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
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
import org.theaterwit.ticketscan.sync.QueueUploader
import org.theaterwit.ticketscan.sync.UploadScheduler
import org.theaterwit.ticketscan.sync.WorkManagerUploadScheduler
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

/**
 * Builds and holds the app's long-lived objects, by hand (no DI framework). One instance,
 * created by [TicketScanApplication]; screens reach it through the application.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val clock: Clock = Clock.systemDefaultZone()

    /** Work that outlives any screen (purging, reacting to pairing changes). */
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

    fun recentScans(limit: Int = ScanRepository.RECENT_SCANS_LIMIT): Flow<List<ScanRecord>> = scanRepository.recent(limit)

    /** Called once from [TicketScanApplication.onCreate]. */
    fun start() {
        appScope.launch { retention.purgeOld(LocalDate.now(clock)) }
        appScope.launch {
            // Paired: download the list now and keep it fresh. Unpaired: stop refreshing.
            pairingStore.state.distinctUntilChangedBy { it is PairingState.Paired }.collect { state ->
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
    }

    /**
     * The one place an unpaired phone loses its door list, whoever cleared the pairing: the usher
     * in Settings, or a 401 seen by a scan, an upload or a door list sync (each calls
     * [PairingStore.clear]). Also runs at start when the phone is not paired, which sweeps up a
     * list left by a pairing lost while the app was not running. Queued scans are kept so they
     * upload after the phone is paired again.
     */
    private suspend fun forgetDoorList() {
        try {
            doorListRepository.deleteAll()
        } catch (e: android.database.SQLException) {
            Log.e(LOG_TAG, "Could not delete the door list after unpairing", e)
        }
    }

    private companion object {
        const val LOG_TAG = "TicketScan"
        const val PAIRING_PREFS = "pairing"
    }
}
