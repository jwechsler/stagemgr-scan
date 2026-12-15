package org.theaterwit.stagemgrscan.store

import org.theaterwit.stagemgrscan.scan.VerdictKind
import java.time.Instant

/** Where a stored scan stands with the server. */
enum class UploadState {
    /** A live scan the server already answered: nothing to upload. */
    NOT_NEEDED,

    /** Answered offline; waits in the queue for upload. Only these rows keep the ticket token. */
    QUEUED,

    /** Uploaded; the server's answer is on the row. */
    UPLOADED,

    /** Uploaded and refused by the server (not logged there); its reason is on the row. */
    REFUSED,
}

/**
 * One scan made on this phone: an entry in Recent scans and, while [uploadState] is
 * [UploadState.QUEUED], in the upload queue. Holds a ticket token and a patron's name,
 * so toString hides both.
 *
 * @property ticketToken kept only while queued; null once the server has answered for it.
 * @property serverResult the server's wire `result` for an uploaded offline scan.
 * @property serverMessage the server's message for an uploaded or refused offline scan.
 * @property isConflict the server's answer for an uploaded offline scan disagrees with what the
 *   phone showed (for example the phone admitted, the server says already admitted). Two
 *   different red answers do not count: see UploadConflict in the sync package.
 */
data class ScanRecord(
    val clientScanId: String,
    val scannedAt: Instant,
    val tokenDigest: String,
    val ticketToken: String?,
    val verdictKind: VerdictKind,
    val headline: String,
    val message: String,
    val holderName: String?,
    val seatsLine: String?,
    val production: String?,
    val wasOffline: Boolean,
    val uploadState: UploadState,
    val serverResult: String? = null,
    val serverMessage: String? = null,
    val isConflict: Boolean = false,
) {
    override fun toString(): String =
        "ScanRecord(clientScanId=$clientScanId, scannedAt=$scannedAt, verdictKind=$verdictKind, " +
            "wasOffline=$wasOffline, uploadState=$uploadState, serverResult=$serverResult, isConflict=$isConflict, " +
            "ticketToken=<hidden>, holderName=<hidden>)"
}
