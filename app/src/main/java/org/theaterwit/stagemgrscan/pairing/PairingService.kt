package org.theaterwit.stagemgrscan.pairing

import org.theaterwit.stagemgrscan.api.ApiResult
import org.theaterwit.stagemgrscan.api.ScannerClient
import org.theaterwit.stagemgrscan.scan.PairingCode

/** What a pairing attempt came to. [Failed.message] is written for an usher. */
sealed interface PairingResult {
    data class Paired(val deviceName: String, val server: String) : PairingResult

    data class Failed(val reason: Reason, val message: String) : PairingResult

    enum class Reason {
        /** The scanned code is not a usable pairing QR. */
        INVALID_QR,

        /** The server answered and refused (expired or used code, rate limit, error). */
        SERVER_REFUSED,

        /** No answer from the server. */
        UNREACHABLE,
    }
}

/** User-visible pairing text; generic, since the server supplies anything house-specific. */
object PairingStrings {
    const val NOT_PAIRING_CODE = "This is not a pairing code. Scan the code on the Scanner devices page in admin."
    const val UNSUPPORTED_VERSION = "This pairing code is from a newer server. Update this app, then scan it again."
    const val MISSING_FIELD = "This pairing code is incomplete. Ask an administrator for a new one."
    const val BAD_SERVER = "This pairing code names a server this app cannot use. Ask an administrator for a new one."
    const val SERVER_REFUSED = "The server did not accept this pairing code. Ask an administrator for a new one."
    const val UNREACHABLE = "Cannot reach the server. Check the phone's connection and scan the code again."
    const val BAD_ANSWER = "The server's answer could not be read. Try again, or ask an administrator."

    fun forProblem(problem: PairingCode.Problem): String = when (problem) {
        PairingCode.Problem.NOT_PAIRING_CODE -> NOT_PAIRING_CODE
        PairingCode.Problem.UNSUPPORTED_VERSION -> UNSUPPORTED_VERSION
        PairingCode.Problem.MISSING_FIELD -> MISSING_FIELD
        PairingCode.Problem.BAD_SERVER -> BAD_SERVER
    }
}

/** Pairs this phone from the text of a scanned pairing QR and saves the result. */
class PairingService(
    private val client: ScannerClient,
    private val store: PairingStore,
) {
    suspend fun pair(scannedText: String): PairingResult {
        val code = when (val parsed = PairingCode.parse(scannedText)) {
            is PairingCode.Result.Valid -> parsed.code
            is PairingCode.Result.Invalid ->
                return PairingResult.Failed(PairingResult.Reason.INVALID_QR, PairingStrings.forProblem(parsed.problem))
        }
        return when (val answer = client.pair(code.server, code.pairingToken)) {
            is ApiResult.Success -> {
                val device = answer.value.device
                val venueName = DeviceVenue.fromWire(device.venue)
                store.save(StoredPairing(code.server, answer.value.deviceToken, device.id, device.name, venueName))
                PairingResult.Paired(device.name, code.server)
            }
            is ApiResult.Unreachable -> refused(PairingResult.Reason.UNREACHABLE, null, PairingStrings.UNREACHABLE)
            is ApiResult.Unauthorized -> refused(PairingResult.Reason.SERVER_REFUSED, answer.message)
            is ApiResult.RateLimited -> refused(PairingResult.Reason.SERVER_REFUSED, answer.message)
            is ApiResult.ServerRejected -> refused(PairingResult.Reason.SERVER_REFUSED, answer.message)
            is ApiResult.Malformed -> refused(PairingResult.Reason.SERVER_REFUSED, null, PairingStrings.BAD_ANSWER)
        }
    }

    private fun refused(
        reason: PairingResult.Reason,
        serverMessage: String?,
        fallback: String = PairingStrings.SERVER_REFUSED,
    ): PairingResult = PairingResult.Failed(reason, serverMessage?.takeIf { it.isNotBlank() } ?: fallback)
}
