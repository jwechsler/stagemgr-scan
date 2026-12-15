package org.theaterwit.stagemgrscan.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `200` answer to `GET /door_list`: today's digital tickets, for answering offline. */
@Serializable
data class DoorList(
    @SerialName("generated_at") val generatedAt: String,
    @SerialName("date") val date: String,
    @SerialName("admission_window_seconds") val admissionWindowSeconds: Long,
    @SerialName("performances") val performances: List<DoorListPerformance> = emptyList(),
    @SerialName("tickets") val tickets: List<DoorListTicket> = emptyList(),
    /**
     * The venue this device is assigned to; the list then holds only that venue's performances
     * and tickets. Absent when the device covers all venues.
     */
    @SerialName("venue") val venue: String? = null,
    /**
     * Development servers only: the frozen "now" the server judges scans against (ISO 8601
     * with offset). The list's date, performances and tickets are then that day's. Absent otherwise.
     */
    @SerialName("pretend_time") val pretendTime: String? = null,
)

@Serializable
data class DoorListPerformance(
    @SerialName("id") val id: Long,
    @SerialName("production") val production: String? = null,
    @SerialName("performance_at") val performanceAt: String,
    @SerialName("venue") val venue: String? = null,
    @SerialName("counts") val counts: PerformanceCounts? = null,
)

@Serializable
data class PerformanceCounts(
    @SerialName("digital_orders") val digitalOrders: Int = 0,
    @SerialName("admitted") val admitted: Int = 0,
)

/**
 * One order on today's list. [tokenDigest] is the lowercase hex SHA-256 of the ticket
 * token; the list never holds a usable ticket code.
 */
@Serializable
data class DoorListTicket(
    @SerialName("token_digest") val tokenDigest: String,
    @SerialName("order_id") val orderId: Long,
    @SerialName("performance_id") val performanceId: Long,
    @SerialName("performance_at") val performanceAt: String,
    @SerialName("holder_name") val holderName: String? = null,
    @SerialName("seating") val seating: String? = null,
    @SerialName("seats") val seats: List<String>? = null,
    @SerialName("ticket_count") val ticketCount: Int? = null,
    @SerialName("status") val status: String,
)

/** Wire values of [DoorListTicket.status]. */
object DoorListStatus {
    const val READY = "ready"
    const val USED = "used"
    const val SEE_BOX_OFFICE = "see_box_office"
    const val NOT_VALID = "not_valid"
}
