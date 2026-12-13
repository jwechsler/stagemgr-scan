package org.theaterwit.stagemgrscan.store.db

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import org.theaterwit.stagemgrscan.api.ApiJson
import org.theaterwit.stagemgrscan.api.WireTime
import org.theaterwit.stagemgrscan.scan.DoorListEntry
import org.theaterwit.stagemgrscan.scan.EntryStatus
import org.theaterwit.stagemgrscan.scan.OfflineDoorList
import org.theaterwit.stagemgrscan.scan.VerdictKind
import org.theaterwit.stagemgrscan.store.DoorListMeta
import org.theaterwit.stagemgrscan.store.ScanRecord
import org.theaterwit.stagemgrscan.store.StoredDoorList
import org.theaterwit.stagemgrscan.store.UploadState
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Conversions between the domain models and Room rows. Plain Kotlin, no database needed. */
object EntityMappers {
    private val SEATS = ListSerializer(String.serializer())

    fun metaEntity(list: StoredDoorList): DoorListMetaEntity = DoorListMetaEntity(
        date = list.meta.date.toString(),
        generatedAt = list.meta.generatedAt?.let(WireTime::format),
        admissionWindowSeconds = list.doorList.admissionWindow.seconds,
        syncedAt = list.meta.syncedAt.toEpochMilli(),
        pretendTime = list.doorList.pretendTime?.let(WireTime::format),
    )

    fun entryEntity(entry: DoorListEntry): DoorListEntryEntity = DoorListEntryEntity(
        tokenDigest = entry.tokenDigest,
        orderId = entry.orderId,
        performanceId = entry.performanceId,
        performanceAt = entry.performanceAt?.let(WireTime::format),
        holderName = entry.holderName,
        seating = entry.seating,
        seatsJson = entry.seats?.let { ApiJson.encodeToString(SEATS, it) },
        ticketCount = entry.ticketCount,
        status = entry.status.name,
        production = entry.production,
    )

    fun meta(entity: DoorListMetaEntity): DoorListMeta = DoorListMeta(
        date = LocalDate.parse(entity.date),
        generatedAt = WireTime.parseOrNull(entity.generatedAt),
        syncedAt = Instant.ofEpochMilli(entity.syncedAt),
    )

    fun offlineDoorList(meta: DoorListMetaEntity, entries: List<DoorListEntryEntity>): OfflineDoorList =
        OfflineDoorList(
            entries = entries.map(::entry),
            admissionWindow = Duration.ofSeconds(meta.admissionWindowSeconds),
            pretendTime = WireTime.parseOrNull(meta.pretendTime),
        )

    fun entry(entity: DoorListEntryEntity): DoorListEntry = DoorListEntry(
        tokenDigest = entity.tokenDigest,
        orderId = entity.orderId,
        performanceId = entity.performanceId,
        performanceAt = WireTime.parseOrNull(entity.performanceAt),
        holderName = entity.holderName,
        seating = entity.seating,
        seats = entity.seatsJson?.let(::seatsOrNull),
        ticketCount = entity.ticketCount,
        status = enumOr(entity.status, EntryStatus.UNKNOWN),
        production = entity.production,
    )

    fun scanEntity(record: ScanRecord): ScanEntity = ScanEntity(
        clientScanId = record.clientScanId,
        scannedAt = record.scannedAt.toEpochMilli(),
        tokenDigest = record.tokenDigest,
        ticketToken = record.ticketToken,
        verdictKind = record.verdictKind.name,
        headline = record.headline,
        message = record.message,
        holderName = record.holderName,
        seatsLine = record.seatsLine,
        production = record.production,
        wasOffline = record.wasOffline,
        uploadState = record.uploadState.name,
        serverResult = record.serverResult,
        serverMessage = record.serverMessage,
        isConflict = record.isConflict,
    )

    fun scanRecord(entity: ScanEntity): ScanRecord = ScanRecord(
        clientScanId = entity.clientScanId,
        scannedAt = Instant.ofEpochMilli(entity.scannedAt),
        tokenDigest = entity.tokenDigest,
        ticketToken = entity.ticketToken,
        verdictKind = enumOr(entity.verdictKind, VerdictKind.SEE_BOX_OFFICE),
        headline = entity.headline,
        message = entity.message,
        holderName = entity.holderName,
        seatsLine = entity.seatsLine,
        production = entity.production,
        wasOffline = entity.wasOffline,
        uploadState = enumOr(entity.uploadState, UploadState.NOT_NEEDED),
        serverResult = entity.serverResult,
        serverMessage = entity.serverMessage,
        isConflict = entity.isConflict,
    )

    /** Unreadable seats (a damaged row) show as no seats rather than crashing the door. */
    private fun seatsOrNull(json: String): List<String>? =
        try {
            ApiJson.decodeFromString(SEATS, json)
        } catch (_: IllegalArgumentException) {
            null
        }

    private inline fun <reified E : Enum<E>> enumOr(name: String, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback
}
