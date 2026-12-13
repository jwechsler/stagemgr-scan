package org.theaterwit.stagemgrscan.store.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** The single row describing the stored door list. Times are wire strings or epoch millis. */
@Entity(tableName = "door_list_meta")
data class DoorListMetaEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: Int = SINGLE_ROW_ID,
    /** ISO date (`2026-12-12`). */
    @ColumnInfo(name = "date") val date: String,
    @ColumnInfo(name = "generated_at") val generatedAt: String?,
    @ColumnInfo(name = "admission_window_seconds") val admissionWindowSeconds: Long,
    @ColumnInfo(name = "synced_at") val syncedAt: Long,
    /** Development servers' frozen "now", ISO 8601 with offset; null for a real list. Added in version 2. */
    @ColumnInfo(name = "pretend_time") val pretendTime: String? = null,
) {
    companion object {
        const val SINGLE_ROW_ID = 0
    }
}

@Entity(tableName = "door_list_entries")
data class DoorListEntryEntity(
    @PrimaryKey @ColumnInfo(name = "token_digest") val tokenDigest: String,
    @ColumnInfo(name = "order_id") val orderId: Long,
    @ColumnInfo(name = "performance_id") val performanceId: Long,
    /** ISO 8601 with offset; null when the wire time was unreadable. */
    @ColumnInfo(name = "performance_at") val performanceAt: String?,
    @ColumnInfo(name = "holder_name") val holderName: String?,
    @ColumnInfo(name = "seating") val seating: String?,
    /** JSON array of seat labels, or null. */
    @ColumnInfo(name = "seats") val seatsJson: String?,
    @ColumnInfo(name = "ticket_count") val ticketCount: Int?,
    /** [org.theaterwit.stagemgrscan.scan.EntryStatus] name. */
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "production") val production: String?,
)

@Entity(
    tableName = "scans",
    indices = [Index(value = ["upload_state", "scanned_at"]), Index(value = ["scanned_at"])],
)
data class ScanEntity(
    @PrimaryKey @ColumnInfo(name = "client_scan_id") val clientScanId: String,
    /** Epoch milliseconds. */
    @ColumnInfo(name = "scanned_at") val scannedAt: Long,
    @ColumnInfo(name = "token_digest") val tokenDigest: String,
    @ColumnInfo(name = "ticket_token") val ticketToken: String?,
    /** [org.theaterwit.stagemgrscan.scan.VerdictKind] name. */
    @ColumnInfo(name = "verdict_kind") val verdictKind: String,
    @ColumnInfo(name = "headline") val headline: String,
    @ColumnInfo(name = "message") val message: String,
    @ColumnInfo(name = "holder_name") val holderName: String?,
    @ColumnInfo(name = "seats_line") val seatsLine: String?,
    @ColumnInfo(name = "production") val production: String?,
    @ColumnInfo(name = "was_offline") val wasOffline: Boolean,
    /** [org.theaterwit.stagemgrscan.store.UploadState] name. */
    @ColumnInfo(name = "upload_state") val uploadState: String,
    @ColumnInfo(name = "server_result") val serverResult: String?,
    @ColumnInfo(name = "server_message") val serverMessage: String?,
    @ColumnInfo(name = "is_conflict") val isConflict: Boolean,
) {
    override fun toString(): String =
        "ScanEntity(clientScanId=$clientScanId, uploadState=$uploadState, ticketToken=<hidden>, holderName=<hidden>)"
}
