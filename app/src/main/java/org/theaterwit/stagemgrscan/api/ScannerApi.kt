package org.theaterwit.stagemgrscan.api

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.OffsetDateTime

/**
 * Client for the stagemgr scanner API (`docs/manual/developer/scanner-api.md`).
 *
 * @param baseUrl the paired server's API base URL, or null when not paired.
 * @param deviceToken the device token, or null when not paired. Never logged.
 * @param dispatcher where blocking network calls run.
 * @param client for live calls; short timeouts so the offline path takes over fast.
 * @param backgroundClient for door list download and batch upload.
 */
class ScannerApi(
    private val baseUrl: () -> String?,
    private val deviceToken: () -> String?,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val client: OkHttpClient = ScannerHttp.liveClient(),
    private val backgroundClient: OkHttpClient = ScannerHttp.backgroundClient(client),
) : ScannerClient {
    /** Trades a one-time pairing code for a device token, at the server named in the pairing QR. */
    override suspend fun pair(serverBaseUrl: String, pairingToken: String): ApiResult<PairingResponse> {
        val request = Request.Builder()
            .url(ApiEndpoints.resolve(serverBaseUrl, ApiEndpoints.PAIRING))
            .post(jsonBody(PairingRequest.serializer(), PairingRequest(pairingToken)))
            .build()
        return execute(client, request, PairingResponse.serializer())
    }

    /** Checks the token and the connection. */
    override suspend fun status(): ApiResult<StatusResponse> =
        authorized(client, ApiEndpoints.STATUS, null, StatusResponse.serializer())

    /** One live scan. [ticketToken] is the scanned text: the ticket URL or the bare token. */
    override suspend fun scan(ticketToken: String, clientScanId: String, scannedAt: OffsetDateTime): ApiResult<ScanOutcome> {
        val body = ScanRequest(ticketToken, clientScanId, WireTime.format(scannedAt))
        return authorized(client, ApiEndpoints.SCANS, jsonBody(ScanRequest.serializer(), body), ScanOutcome.serializer())
    }

    /**
     * Uploads part of the offline queue: at most [MAX_BATCH_SIZE] items, answered in order.
     * Sending the same `client_scan_id` again is safe; the server returns the stored outcome.
     */
    override suspend fun uploadBatch(items: List<ScanRequest>): ApiResult<List<BatchItemResult>> {
        require(items.size <= MAX_BATCH_SIZE) { "A batch holds at most $MAX_BATCH_SIZE scans, got ${items.size}" }
        if (items.isEmpty()) return ApiResult.Success(emptyList())
        val request = authorizedRequest(ApiEndpoints.SCANS_BATCH, jsonBody(BatchRequest.serializer(), BatchRequest(items)))
            ?: return NOT_PAIRED
        return execute(backgroundClient, request, "batch answer", BatchResults::parse)
    }

    /** Today's tickets, for answering offline. */
    override suspend fun doorList(): ApiResult<DoorList> =
        authorized(backgroundClient, ApiEndpoints.DOOR_LIST, null, DoorList.serializer())

    private suspend fun <T> authorized(
        httpClient: OkHttpClient,
        path: String,
        body: RequestBody?,
        serializer: KSerializer<T>,
    ): ApiResult<T> {
        val request = authorizedRequest(path, body) ?: return NOT_PAIRED
        return execute(httpClient, request, serializer)
    }

    /** A GET (no [body]) or POST to [path] with the bearer token; null when not paired. */
    private fun authorizedRequest(path: String, body: RequestBody?): Request? {
        val base = baseUrl() ?: return null
        val token = deviceToken()?.takeIf { it.isNotBlank() } ?: return null
        val builder = Request.Builder()
            .url(ApiEndpoints.resolve(base, path))
            .header(AUTHORIZATION, "$BEARER $token")
        return (if (body == null) builder.get() else builder.post(body)).build()
    }

    private suspend fun <T> execute(httpClient: OkHttpClient, request: Request, serializer: KSerializer<T>): ApiResult<T> =
        execute(httpClient, request, serializer.descriptor.serialName.substringAfterLast('.')) { ApiJson.decodeFromString(serializer, it) }

    private suspend fun <T> execute(
        httpClient: OkHttpClient,
        request: Request,
        typeName: String,
        decode: (String) -> T,
    ): ApiResult<T> = withContext(dispatcher) {
        try {
            httpClient.newCall(request.newBuilder().header(ACCEPT, JSON_TYPE).build()).execute().use { response ->
                ResponseReader.read(response.code, response.body.string(), typeName, decode)
            }
        } catch (e: IOException) {
            ApiResult.Unreachable(e)
        }
    }

    private fun <T> jsonBody(serializer: KSerializer<T>, value: T): RequestBody =
        ApiJson.encodeToString(serializer, value).toRequestBody(JSON_MEDIA_TYPE)

    companion object {
        /** The server refuses a batch of more than this many scans (`413 batch_too_large`). */
        const val MAX_BATCH_SIZE = 500

        private const val AUTHORIZATION = "Authorization"
        private const val BEARER = "Bearer"
        private const val ACCEPT = "Accept"
        private const val JSON_TYPE = "application/json"
        private val JSON_MEDIA_TYPE = "$JSON_TYPE; charset=utf-8".toMediaType()
        private val NOT_PAIRED = ApiResult.Unauthorized(message = null)
    }
}
