package org.theaterwit.stagemgrscan.api

/** Turns an HTTP status and body into an [ApiResult]. No I/O, so it is testable alone. */
internal object ResponseReader {
    private const val HTTP_UNAUTHORIZED = 401
    private const val HTTP_TOO_MANY_REQUESTS = 429
    private val SUCCESS = 200..299

    fun <T> read(status: Int, body: String, typeName: String, decode: (String) -> T): ApiResult<T> {
        if (status in SUCCESS) return decodeSuccess(body, typeName, decode)
        val envelope = envelopeOrNull(body)
        return when (status) {
            HTTP_UNAUTHORIZED -> ApiResult.Unauthorized(envelope?.message)
            HTTP_TOO_MANY_REQUESTS -> ApiResult.RateLimited(envelope?.message)
            else -> ApiResult.ServerRejected(status, envelope?.error, envelope?.message)
        }
    }

    private fun <T> decodeSuccess(body: String, typeName: String, decode: (String) -> T): ApiResult<T> =
        try {
            ApiResult.Success(decode(body))
        } catch (_: IllegalArgumentException) {
            // SerializationException is an IllegalArgumentException. Its message can quote
            // the body (a pairing answer holds the device token), so it is not kept.
            ApiResult.Malformed("Response body is not a valid $typeName")
        }

    /**
     * The error envelope, or null when the body is not one (a proxy's HTML error page,
     * an empty body): the status alone then describes the failure.
     */
    private fun envelopeOrNull(body: String): ErrorEnvelope? {
        if (body.isBlank()) return null
        return try {
            ApiJson.decodeFromString(ErrorEnvelope.serializer(), body)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
