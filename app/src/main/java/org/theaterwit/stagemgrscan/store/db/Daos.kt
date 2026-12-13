package org.theaterwit.stagemgrscan.store.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class DoorListDao {
    @Query("SELECT synced_at FROM door_list_meta WHERE id = ${DoorListMetaEntity.SINGLE_ROW_ID}")
    abstract fun syncedAt(): Flow<Long?>

    @Query("SELECT pretend_time FROM door_list_meta WHERE id = ${DoorListMetaEntity.SINGLE_ROW_ID}")
    abstract fun pretendTime(): Flow<String?>

    @Query("SELECT * FROM door_list_meta WHERE id = ${DoorListMetaEntity.SINGLE_ROW_ID}")
    abstract suspend fun meta(): DoorListMetaEntity?

    @Query("SELECT * FROM door_list_entries")
    abstract suspend fun entries(): List<DoorListEntryEntity>

    @Query("UPDATE door_list_entries SET status = :status WHERE token_digest = :tokenDigest")
    abstract suspend fun setStatus(tokenDigest: String, status: String)

    @Query("DELETE FROM door_list_entries")
    abstract suspend fun deleteEntries()

    @Query("DELETE FROM door_list_meta")
    abstract suspend fun deleteMeta()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertMeta(meta: DoorListMetaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertEntries(entries: List<DoorListEntryEntity>)

    /** The old list goes and the new one arrives together, or neither happens. */
    @Transaction
    open suspend fun replace(meta: DoorListMetaEntity, entries: List<DoorListEntryEntity>) {
        deleteEntries()
        deleteMeta()
        insertMeta(meta)
        insertEntries(entries)
    }

    @Transaction
    open suspend fun deleteAll() {
        deleteEntries()
        deleteMeta()
    }
}

@Dao
interface ScanDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(scan: ScanEntity)

    @Query("SELECT * FROM scans ORDER BY scanned_at DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<ScanEntity>>

    @Query("SELECT * FROM scans WHERE upload_state = :state ORDER BY scanned_at ASC LIMIT :limit")
    suspend fun oldestInState(state: String, limit: Int): List<ScanEntity>

    @Query("SELECT COUNT(*) FROM scans WHERE upload_state = :state")
    fun countInState(state: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM scans WHERE upload_state = :state")
    suspend fun countInStateNow(state: String): Int

    @Query(
        "UPDATE scans SET upload_state = :state, server_result = :serverResult, server_message = :serverMessage, " +
            "is_conflict = :isConflict, ticket_token = NULL WHERE client_scan_id = :clientScanId",
    )
    suspend fun recordAnswer(
        clientScanId: String,
        state: String,
        serverResult: String?,
        serverMessage: String?,
        isConflict: Boolean,
    )

    @Query("SELECT DISTINCT token_digest FROM scans WHERE was_offline = 1 AND verdict_kind = :verdictKind")
    suspend fun offlineDigestsWithVerdict(verdictKind: String): List<String>

    @Query("DELETE FROM scans WHERE scanned_at < :cutoffMillis AND upload_state != :keepState")
    suspend fun deleteBefore(cutoffMillis: Long, keepState: String)
}
