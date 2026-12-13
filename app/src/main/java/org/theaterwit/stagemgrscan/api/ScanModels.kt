package org.theaterwit.stagemgrscan.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One scan, live (`POST /scans`) or queued (an item of `POST /scans/batch`).
 * [scannedAt] is ISO 8601 with a UTC offset. Holds the ticket token, so toString hides it.
 */
@Serializable
data class ScanRequest(
    @SerialName("ticket_token") val ticketToken: String,
    @SerialName("client_scan_id") val clientScanId: String,
    @SerialName("scanned_at") val scannedAt: String,
) {
    override fun toString(): String =
        "ScanRequest(ticketToken=<hidden>, clientScanId=$clientScanId, scannedAt=$scannedAt)"
}

/** Body of `POST /scans/batch`. */
@Serializable
data class BatchRequest(
    @SerialName("scans") val scans: List<ScanRequest>,
)

/**
 * The outcome of a scan, as the server sends it. Only `result` is always present;
 * order details appear whenever the token matched an order. Times are ISO 8601 strings.
 */
@Serializable
data class ScanOutcome(
    @SerialName("result") val result: String,
    @SerialName("message") val message: String? = null,
    @SerialName("order_id") val orderId: Long? = null,
    @SerialName("holder_name") val holderName: String? = null,
    @SerialName("seating") val seating: String? = null,
    @SerialName("seats") val seats: List<String>? = null,
    @SerialName("ticket_count") val ticketCount: Int? = null,
    @SerialName("production") val production: String? = null,
    @SerialName("performance_at") val performanceAt: String? = null,
    @SerialName("first_admitted_at") val firstAdmittedAt: String? = null,
    @SerialName("first_admitted_via") val firstAdmittedVia: String? = null,
    @SerialName("first_admitted_by") val firstAdmittedBy: String? = null,
)

/** Wire values of [ScanOutcome.result]. A newer server may send others. */
object ScanResults {
    const val ADMITTED = "admitted"
    const val ALREADY_ADMITTED = "already_admitted"
    const val WRONG_PERFORMANCE = "wrong_performance"
    const val SEE_BOX_OFFICE = "see_box_office"
    const val NOT_VALID = "not_valid"
}

/** Wire values of `seating`. */
object Seating {
    const val RESERVED = "reserved"
    const val GENERAL = "general"
}

/** One item of a batch answer: the outcome of a valid item, or why an item was refused. */
sealed interface BatchItemResult {
    val clientScanId: String

    data class Outcome(override val clientScanId: String, val outcome: ScanOutcome) : BatchItemResult

    /** The item was refused and not logged; the server says why in [message]. */
    data class Refused(
        override val clientScanId: String,
        val error: String,
        val message: String?,
    ) : BatchItemResult
}
