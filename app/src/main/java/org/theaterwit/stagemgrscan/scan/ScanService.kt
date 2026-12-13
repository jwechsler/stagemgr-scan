package org.theaterwit.stagemgrscan.scan

import org.theaterwit.stagemgrscan.api.ApiResult
import org.theaterwit.stagemgrscan.api.ScannerClient
import org.theaterwit.stagemgrscan.pairing.PairingStore
import org.theaterwit.stagemgrscan.store.DoorListRepository
import org.theaterwit.stagemgrscan.store.ScanRecord
import org.theaterwit.stagemgrscan.store.ScanRepository
import org.theaterwit.stagemgrscan.store.UploadState
import org.theaterwit.stagemgrscan.sync.UploadScheduler
import java.time.Clock
import java.time.OffsetDateTime
import java.util.UUID

/** What one scan came to, for the scan screen. */
sealed interface ScanFlowResult {
    /** Show this full-screen result. */
    data class Verdict(val verdict: ScanVerdict) : ScanFlowResult

    /** The server no longer knows this phone: the pairing is cleared; stop scanning and show pairing. */
    data object Unpaired : ScanFlowResult
}

/**
 * One scan from camera text to verdict: asks the server, falls back to the door list when
 * the server cannot answer, and records every ticket scan (see [ScanRecord]).
 *
 * The same `client_scan_id` serves the live attempt and, when that fails, the queued upload,
 * so a live request whose reply was lost is not counted twice by the server.
 */
class ScanService(
    private val client: ScannerClient,
    private val pairing: PairingStore,
    private val doorLists: DoorListRepository,
    private val scans: ScanRepository,
    private val scheduler: UploadScheduler,
    private val clock: Clock,
    /** False when the phone has no network at all: judge from the door list at once instead of waiting out the timeout. */
    private val isOnline: () -> Boolean = { true },
    private val newScanId: () -> String = { UUID.randomUUID().toString() },
) {
    suspend fun scan(scannedText: String): ScanFlowResult {
        val code = TicketCode.parse(scannedText) ?: return ScanFlowResult.Verdict(ScanVerdict.notATicketCode())
        val scanId = newScanId()
        val scannedAt = OffsetDateTime.now(clock)
        if (!isOnline()) return answerOffline(code, scanId, scannedAt)
        return when (val answer = client.scan(code.token, scanId, scannedAt)) {
            is ApiResult.Success -> answeredLive(code, scanId, scannedAt, OutcomeMapper.toVerdict(answer.value))
            is ApiResult.Unauthorized -> {
                pairing.clear()
                ScanFlowResult.Unpaired
            }
            is ApiResult.ServerRejected ->
                if (answer.status in CLIENT_ERRORS) {
                    refusedLive(code, scanId, scannedAt, answer.message)
                } else {
                    answerOffline(code, scanId, scannedAt)
                }
            is ApiResult.Unreachable, is ApiResult.RateLimited, is ApiResult.Malformed ->
                answerOffline(code, scanId, scannedAt)
        }
    }

    private suspend fun answeredLive(code: TicketCode, scanId: String, scannedAt: OffsetDateTime, verdict: ScanVerdict): ScanFlowResult {
        scans.add(record(code, scanId, scannedAt, verdict, UploadState.NOT_NEEDED))
        if (verdict.kind in ADMITTED_KINDS) doorLists.markUsed(code.digest)
        return ScanFlowResult.Verdict(verdict)
    }

    /** A 4xx (not 401 or 429): the server judged the request itself bad, so retrying will not help. */
    private suspend fun refusedLive(code: TicketCode, scanId: String, scannedAt: OffsetDateTime, message: String?): ScanFlowResult {
        val kind = VerdictKind.SEE_BOX_OFFICE
        val verdict = ScanVerdict(
            kind = kind,
            headline = ScanVerdict.headlineFor(kind),
            message = message?.takeIf { it.isNotBlank() } ?: OutcomeMapper.defaultMessage(kind),
        )
        scans.add(record(code, scanId, scannedAt, verdict, UploadState.NOT_NEEDED))
        return ScanFlowResult.Verdict(verdict)
    }

    private suspend fun answerOffline(code: TicketCode, scanId: String, scannedAt: OffsetDateTime): ScanFlowResult {
        val verdict = OfflineJudge.judge(code, doorLists.load(), scans.offlineAdmittedDigests(), scannedAt.toInstant())
        scans.add(record(code, scanId, scannedAt, verdict, UploadState.QUEUED))
        scheduler.requestUpload()
        return ScanFlowResult.Verdict(verdict)
    }

    private fun record(
        code: TicketCode,
        scanId: String,
        scannedAt: OffsetDateTime,
        verdict: ScanVerdict,
        state: UploadState,
    ): ScanRecord = ScanRecord(
        clientScanId = scanId,
        scannedAt = scannedAt.toInstant(),
        tokenDigest = code.digest,
        ticketToken = if (state == UploadState.QUEUED) code.token else null,
        verdictKind = verdict.kind,
        headline = verdict.headline,
        message = verdict.message,
        holderName = verdict.holderName,
        seatsLine = verdict.seatsLine,
        production = verdict.production,
        wasOffline = verdict.isOffline,
        uploadState = state,
    )

    companion object {
        /** Server answers meaning the order is now admitted, so the door list entry becomes used. */
        val ADMITTED_KINDS: Set<VerdictKind> = setOf(VerdictKind.ADMITTED, VerdictKind.ALREADY_ADMITTED)

        /** 4xx statuses that end a live scan with a red verdict; 401 and 429 are handled apart. */
        private val CLIENT_ERRORS = 400..499
    }
}
