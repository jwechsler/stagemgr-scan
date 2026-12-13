package org.theaterwit.stagemgrscan.scan

import org.theaterwit.stagemgrscan.api.DoorList
import org.theaterwit.stagemgrscan.api.DoorListStatus
import org.theaterwit.stagemgrscan.api.DoorListTicket
import org.theaterwit.stagemgrscan.api.WireTime
import java.time.Duration
import java.time.OffsetDateTime

/** A door list entry's status. [UNKNOWN] is a value from a newer server. */
enum class EntryStatus {
    READY, USED, SEE_BOX_OFFICE, NOT_VALID, UNKNOWN;

    companion object {
        fun fromWire(status: String): EntryStatus = when (status) {
            DoorListStatus.READY -> READY
            DoorListStatus.USED -> USED
            DoorListStatus.SEE_BOX_OFFICE -> SEE_BOX_OFFICE
            DoorListStatus.NOT_VALID -> NOT_VALID
            else -> UNKNOWN
        }
    }
}

/** One stored door list ticket. [performanceAt] is null when the wire time was unreadable. */
data class DoorListEntry(
    val tokenDigest: String,
    val orderId: Long,
    val performanceId: Long,
    val performanceAt: OffsetDateTime?,
    val holderName: String?,
    val seating: String?,
    val seats: List<String>?,
    val ticketCount: Int?,
    val status: EntryStatus,
    /** Production name, from the list's performances; null when the list does not name it. */
    val production: String?,
) {
    companion object {
        fun fromWire(ticket: DoorListTicket, production: String?): DoorListEntry = DoorListEntry(
            tokenDigest = ticket.tokenDigest.lowercase(),
            orderId = ticket.orderId,
            performanceId = ticket.performanceId,
            performanceAt = WireTime.parseOrNull(ticket.performanceAt),
            holderName = ticket.holderName,
            seating = ticket.seating,
            seats = ticket.seats,
            ticketCount = ticket.ticketCount,
            status = EntryStatus.fromWire(ticket.status),
            production = production,
        )
    }
}

/** The door list as the offline judge uses it: entries by digest and the admission window. */
data class OfflineDoorList(
    val entries: List<DoorListEntry>,
    val admissionWindow: Duration,
    /**
     * The development server's frozen "now", or null for a real list. When set, the offline
     * judge measures the admission window from it instead of the scan's real time.
     */
    val pretendTime: OffsetDateTime? = null,
) {
    private val byDigest: Map<String, DoorListEntry> = entries.associateBy { it.tokenDigest }

    fun find(digest: String): DoorListEntry? = byDigest[digest.lowercase()]

    companion object {
        fun fromWire(doorList: DoorList): OfflineDoorList {
            val productions = doorList.performances.associate { it.id to it.production }
            return OfflineDoorList(
                entries = doorList.tickets.map { DoorListEntry.fromWire(it, productions[it.performanceId]) },
                admissionWindow = Duration.ofSeconds(doorList.admissionWindowSeconds),
                pretendTime = WireTime.parseOrNull(doorList.pretendTime),
            )
        }
    }
}
