package org.theaterwit.stagemgrscan.store

import kotlinx.coroutines.flow.Flow
import org.theaterwit.stagemgrscan.scan.OfflineDoorList
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

/** The list's own facts, kept beside its entries. */
data class DoorListMeta(
    /** The server's day the list is for. */
    val date: LocalDate,
    /** When the server built it; null when its time was unreadable. */
    val generatedAt: OffsetDateTime?,
    /** When this phone stored it. */
    val syncedAt: Instant,
)

/** A downloaded door list as stored: its facts and the entries the offline judge reads. */
data class StoredDoorList(
    val meta: DoorListMeta,
    val doorList: OfflineDoorList,
)

/** The stored door list. Holds patron names: app-private storage only. */
interface DoorListRepository {
    /** When the list was last downloaded, or null when the phone has none. */
    val lastSyncedAt: Flow<Instant?>

    /** The stored list's pretend time (development servers only), or null for a real list or none. */
    val pretendTime: Flow<OffsetDateTime?>

    /** Swaps the stored list for [list] in one transaction. */
    suspend fun replace(list: StoredDoorList)

    /** The stored list for the offline judge, or null when there is none. */
    suspend fun load(): OfflineDoorList?

    /** Marks an entry used, so a later offline scan of that code is yellow. No-op when absent. */
    suspend fun markUsed(tokenDigest: String)

    /** Deletes the list when [DataRetention.isDoorListStale] says so. */
    suspend fun purgeOld(today: LocalDate)

    /** Deletes the list whatever its date: the phone is no longer paired, so it may not keep patron names. */
    suspend fun deleteAll()
}

/** Every scan this phone makes: the upload queue and Recent scans. */
interface ScanRepository {
    val queuedCount: Flow<Int>

    /** Newest first, at most [limit]. */
    fun recent(limit: Int = RECENT_SCANS_LIMIT): Flow<List<ScanRecord>>

    suspend fun add(record: ScanRecord)

    /** Queued scans, oldest first, at most [limit]. */
    suspend fun oldestQueued(limit: Int): List<ScanRecord>

    suspend fun queuedCountNow(): Int

    /** Records the server's answer for an uploaded offline scan and forgets its ticket token. */
    suspend fun markUploaded(clientScanId: String, serverResult: String, serverMessage: String?, isConflict: Boolean)

    /** Records that the server refused an uploaded scan and forgets its ticket token. */
    suspend fun markRefused(clientScanId: String, serverMessage: String?)

    /** Digests of tickets this phone admitted while offline. */
    suspend fun offlineAdmittedDigests(): Set<String>

    /** Deletes scans made before [cutoff], except those still waiting for upload. */
    suspend fun purgeBefore(cutoff: Instant)

    companion object {
        /** How many scans the Recent scans screen shows. */
        const val RECENT_SCANS_LIMIT = 50
    }
}
