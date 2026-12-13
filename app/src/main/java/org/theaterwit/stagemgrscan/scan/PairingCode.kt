package org.theaterwit.stagemgrscan.scan

import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.theaterwit.stagemgrscan.api.ApiJson
import org.theaterwit.stagemgrscan.api.PairingPayload

/** A checked pairing QR: where to pair and the one-time code. toString hides the code. */
class PairingCode private constructor(val server: String, val pairingToken: String) {
    override fun equals(other: Any?): Boolean =
        other is PairingCode && other.server == server && other.pairingToken == pairingToken

    override fun hashCode(): Int = 31 * server.hashCode() + pairingToken.hashCode()

    override fun toString(): String = "PairingCode(server=$server, pairingToken=<hidden>)"

    /** Why a scanned code is not a usable pairing code. */
    enum class Problem {
        /** Not JSON, or not a JSON object: probably not a pairing QR at all. */
        NOT_PAIRING_CODE,

        /** A payload version this app does not understand (a newer server). */
        UNSUPPORTED_VERSION,

        /** `server` or `pairing_token` missing or blank. */
        MISSING_FIELD,

        /** `server` is not an http(s) URL. */
        BAD_SERVER,
    }

    sealed interface Result {
        data class Valid(val code: PairingCode) : Result

        data class Invalid(val problem: Problem) : Result
    }

    companion object {
        const val SUPPORTED_VERSION = 1
        private val WEB_SCHEMES = setOf("http", "https")

        fun parse(scannedText: String): Result {
            val payload = decodeOrNull(scannedText) ?: return Result.Invalid(Problem.NOT_PAIRING_CODE)
            if (payload.version != SUPPORTED_VERSION) return Result.Invalid(Problem.UNSUPPORTED_VERSION)
            val server = payload.server?.trim()
            val token = payload.pairingToken?.trim()
            if (server.isNullOrEmpty() || token.isNullOrEmpty()) return Result.Invalid(Problem.MISSING_FIELD)
            val url = server.toHttpUrlOrNull()
            if (url == null || url.scheme !in WEB_SCHEMES) return Result.Invalid(Problem.BAD_SERVER)
            return Result.Valid(PairingCode(server, token))
        }

        private fun decodeOrNull(text: String): PairingPayload? =
            try {
                val element = ApiJson.parseToJsonElement(text.trim())
                if (element is JsonObject) ApiJson.decodeFromJsonElement(PairingPayload.serializer(), element) else null
            } catch (_: IllegalArgumentException) {
                // Not JSON, or fields of the wrong type: not a pairing code this app can use.
                null
            }
    }
}
