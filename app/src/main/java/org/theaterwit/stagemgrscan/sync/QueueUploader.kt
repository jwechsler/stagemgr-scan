package org.theaterwit.stagemgrscan.sync

import org.theaterwit.stagemgrscan.api.ApiResult
import org.theaterwit.stagemgrscan.api.BatchItemResult
import org.theaterwit.stagemgrscan.api.ScanRequest
import org.theaterwit.stagemgrscan.api.ScannerApi
import org.theaterwit.stagemgrscan.api.ScannerClient
import org.theaterwit.stagemgrscan.api.WireTime
import org.theaterwit.stagemgrscan.pairing.PairingStore
import org.theaterwit.stagemgrscan.scan.OutcomeMapper
import org.theaterwit.stagemgrscan.scan.ScanService
import org.theaterwit.stagemgrscan.store.DoorListRepository
import org.theaterwit.stagemgrscan.store.ScanRecord
import org.theaterwit.stagemgrscan.store.ScanRepository
import java.time.Clock
import java.time.OffsetDateTime

/** Why an upload stopped before the queue was empty. */
enum class UploadFailure(val isRetryable: Boolean) {
    /** The server no longer knows this phone; the pairing has been cleared. */
    UNAUTHORIZED(false),
    UNREACHABLE(true),
    RATE_LIMITED(true),

    /** A 5xx: try again later. */
    SERVER_ERROR(true),

    /** A 4xx for the whole batch, or an answer that could not be matched to the scans sent. */
    REJECTED(false),
}

/** What one upload run did. [stillWaiting] is the queue size afterwards. */
data class UploadSummary(
    val uploaded: Int,
    val conflicts: Int,
    val refused: Int,
    val stillWaiting: Int,
    val failure: UploadFailure? = null,
)

/**
 * Sends the offline queue, oldest first, in batches of at most [batchSize]. Each answered
 * scan leaves the queue and forgets its ticket token; a failed call leaves every scan queued
 * (sending one again is safe: the server returns the stored outcome for a repeated id).
 */
class QueueUploader(
    private val client: ScannerClient,
    private val pairing: PairingStore,
    private val scans: ScanRepository,
    private val doorLists: DoorListRepository,
    private val clock: Clock,
    private val batchSize: Int = ScannerApi.MAX_BATCH_SIZE,
) {
    private data class Tally(val uploaded: Int = 0, val conflicts: Int = 0, val refused: Int = 0) {
        operator fun plus(other: Tally) = Tally(uploaded + other.uploaded, conflicts + other.conflicts, refused + other.refused)
    }

    suspend fun upload(): UploadSummary {
        var total = Tally()
        var failure: UploadFailure? = null
        while (failure == null) {
            val batch = scans.oldestQueued(batchSize)
            if (batch.isEmpty()) break
            when (val answer = client.uploadBatch(batch.map(::request))) {
                is ApiResult.Success -> {
                    val tally = record(batch, answer.value)
                    total += tally
                    // An answer naming none of the scans sent would loop forever; stop instead.
                    if (tally == Tally()) failure = UploadFailure.REJECTED
                }
                is ApiResult.Unauthorized -> {
                    pairing.clear()
                    failure = UploadFailure.UNAUTHORIZED
                }
                is ApiResult.Unreachable -> failure = UploadFailure.UNREACHABLE
                is ApiResult.RateLimited -> failure = UploadFailure.RATE_LIMITED
                is ApiResult.ServerRejected ->
                    failure = if (answer.status >= SERVER_ERROR_FLOOR) UploadFailure.SERVER_ERROR else UploadFailure.REJECTED
                is ApiResult.Malformed -> failure = UploadFailure.REJECTED
            }
        }
        return UploadSummary(total.uploaded, total.conflicts, total.refused, scans.queuedCountNow(), failure)
    }

    private suspend fun record(batch: List<ScanRecord>, results: List<BatchItemResult>): Tally {
        val sent = batch.associateBy { it.clientScanId }
        var tally = Tally()
        for (result in results) {
            val scan = sent[result.clientScanId] ?: continue
            tally += when (result) {
                is BatchItemResult.Outcome -> recordOutcome(scan, result)
                is BatchItemResult.Refused -> {
                    scans.markRefused(scan.clientScanId, result.message?.takeIf { it.isNotBlank() } ?: result.error)
                    Tally(refused = 1)
                }
            }
        }
        return tally
    }

    private suspend fun recordOutcome(scan: ScanRecord, result: BatchItemResult.Outcome): Tally {
        val serverKind = OutcomeMapper.kindFor(result.outcome.result)
        val isConflict = UploadConflict.isConflict(phoneKind = scan.verdictKind, serverKind = serverKind)
        scans.markUploaded(scan.clientScanId, result.outcome.result, result.outcome.message, isConflict)
        if (serverKind in ScanService.ADMITTED_KINDS) doorLists.markUsed(scan.tokenDigest)
        return Tally(uploaded = 1, conflicts = if (isConflict) 1 else 0)
    }

    /**
     * A queued row always keeps its token (see [ScanRecord.ticketToken]); an empty one is
     * sent anyway so the server refuses it and the row leaves the queue.
     */
    private fun request(scan: ScanRecord): ScanRequest = ScanRequest(
        ticketToken = scan.ticketToken.orEmpty(),
        clientScanId = scan.clientScanId,
        scannedAt = WireTime.format(OffsetDateTime.ofInstant(scan.scannedAt, clock.zone)),
    )

    private companion object {
        const val SERVER_ERROR_FLOOR = 500
    }
}
