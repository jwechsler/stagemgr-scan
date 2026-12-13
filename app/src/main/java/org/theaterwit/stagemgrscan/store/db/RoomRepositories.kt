package org.theaterwit.stagemgrscan.store.db

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.theaterwit.stagemgrscan.api.WireTime
import org.theaterwit.stagemgrscan.scan.EntryStatus
import org.theaterwit.stagemgrscan.scan.OfflineDoorList
import org.theaterwit.stagemgrscan.scan.VerdictKind
import org.theaterwit.stagemgrscan.store.DataRetention
import org.theaterwit.stagemgrscan.store.DoorListRepository
import org.theaterwit.stagemgrscan.store.ScanRecord
import org.theaterwit.stagemgrscan.store.ScanRepository
import org.theaterwit.stagemgrscan.store.StoredDoorList
import org.theaterwit.stagemgrscan.store.UploadState
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

class RoomDoorListRepository(private val dao: DoorListDao) : DoorListRepository {
    override val lastSyncedAt: Flow<Instant?> = dao.syncedAt().map { millis -> millis?.let(Instant::ofEpochMilli) }

    override val pretendTime: Flow<OffsetDateTime?> = dao.pretendTime().map(WireTime::parseOrNull)

    override suspend fun replace(list: StoredDoorList) {
        dao.replace(EntityMappers.metaEntity(list), list.doorList.entries.map(EntityMappers::entryEntity))
    }

    override suspend fun load(): OfflineDoorList? {
        val meta = dao.meta() ?: return null
        return EntityMappers.offlineDoorList(meta, dao.entries())
    }

    override suspend fun markUsed(tokenDigest: String) {
        dao.setStatus(tokenDigest.lowercase(), EntryStatus.USED.name)
    }

    override suspend fun purgeOld(today: LocalDate) {
        val meta = dao.meta() ?: return
        val listDate = try {
            LocalDate.parse(meta.date)
        } catch (_: DateTimeParseException) {
            null
        }
        if (DataRetention.isDoorListStale(listDate, hasPretendTime = meta.pretendTime != null, today)) dao.deleteAll()
    }

    override suspend fun deleteAll() {
        dao.deleteAll()
    }
}

class RoomScanRepository(private val dao: ScanDao) : ScanRepository {
    override val queuedCount: Flow<Int> = dao.countInState(UploadState.QUEUED.name)

    override fun recent(limit: Int): Flow<List<ScanRecord>> =
        dao.recent(limit).map { rows -> rows.map(EntityMappers::scanRecord) }

    override suspend fun add(record: ScanRecord) {
        dao.insert(EntityMappers.scanEntity(record))
    }

    override suspend fun oldestQueued(limit: Int): List<ScanRecord> =
        dao.oldestInState(UploadState.QUEUED.name, limit).map(EntityMappers::scanRecord)

    override suspend fun queuedCountNow(): Int = dao.countInStateNow(UploadState.QUEUED.name)

    override suspend fun markUploaded(clientScanId: String, serverResult: String, serverMessage: String?, isConflict: Boolean) {
        dao.recordAnswer(clientScanId, UploadState.UPLOADED.name, serverResult, serverMessage, isConflict)
    }

    override suspend fun markRefused(clientScanId: String, serverMessage: String?) {
        dao.recordAnswer(clientScanId, UploadState.REFUSED.name, null, serverMessage, isConflict = false)
    }

    override suspend fun offlineAdmittedDigests(): Set<String> =
        dao.offlineDigestsWithVerdict(VerdictKind.ADMITTED.name).toSet()

    override suspend fun purgeBefore(cutoff: Instant) {
        dao.deleteBefore(cutoff.toEpochMilli(), UploadState.QUEUED.name)
    }
}
