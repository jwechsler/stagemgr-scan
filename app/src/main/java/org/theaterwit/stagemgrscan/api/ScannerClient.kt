package org.theaterwit.stagemgrscan.api

import java.time.OffsetDateTime

/**
 * The scanner API as the flow classes see it. [ScannerApi] is the real one; tests pass
 * an in-memory fake. See [ScannerApi] for what each call does.
 */
interface ScannerClient {
    suspend fun pair(serverBaseUrl: String, pairingToken: String): ApiResult<PairingResponse>

    suspend fun status(): ApiResult<StatusResponse>

    suspend fun scan(ticketToken: String, clientScanId: String, scannedAt: OffsetDateTime): ApiResult<ScanOutcome>

    suspend fun uploadBatch(items: List<ScanRequest>): ApiResult<List<BatchItemResult>>

    suspend fun doorList(): ApiResult<DoorList>
}
