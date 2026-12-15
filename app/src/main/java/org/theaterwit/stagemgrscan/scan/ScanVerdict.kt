package org.theaterwit.stagemgrscan.scan

import java.time.OffsetDateTime

/** The full-screen colour an usher sees. */
enum class VerdictColour { GREEN, YELLOW, RED }

enum class VerdictKind(val colour: VerdictColour) {
    ADMITTED(VerdictColour.GREEN),
    ALREADY_ADMITTED(VerdictColour.YELLOW),
    // Red, not yellow: the patron cannot be admitted to this performance, so the usher
    // sends them to the box office; yellow is kept for an order that was already admitted.
    WRONG_PERFORMANCE(VerdictColour.RED),
    SEE_BOX_OFFICE(VerdictColour.RED),
    NOT_VALID(VerdictColour.RED),
}

/** How an order was first admitted (`already_admitted` only). Any field may be unknown. */
data class FirstAdmission(
    val at: OffsetDateTime?,
    /** `"digital"`, `"paper"` or null. */
    val via: String?,
    /** The admitting device's name for a digital admission, else null. */
    val by: String?,
)

/**
 * What the result screen shows, whether the answer came from the server or from the
 * door list. [seatsLine] is the seat labels (reserved) or "N tickets" (general).
 */
data class ScanVerdict(
    val kind: VerdictKind,
    val headline: String,
    val message: String,
    val holderName: String? = null,
    val seatsLine: String? = null,
    val production: String? = null,
    val performanceAt: OffsetDateTime? = null,
    val firstAdmitted: FirstAdmission? = null,
    val isOffline: Boolean = false,
) {
    val colour: VerdictColour get() = kind.colour

    companion object {
        fun headlineFor(kind: VerdictKind): String = when (kind) {
            VerdictKind.ADMITTED -> ScanStrings.HEADLINE_ADMITTED
            VerdictKind.ALREADY_ADMITTED -> ScanStrings.HEADLINE_ALREADY_ADMITTED
            VerdictKind.WRONG_PERFORMANCE -> ScanStrings.HEADLINE_WRONG_PERFORMANCE
            VerdictKind.SEE_BOX_OFFICE -> ScanStrings.HEADLINE_SEE_BOX_OFFICE
            VerdictKind.NOT_VALID -> ScanStrings.HEADLINE_NOT_VALID
        }

        /** Red, answered on the phone: the scanned text is not a ticket code. */
        fun notATicketCode(isOffline: Boolean = false): ScanVerdict = ScanVerdict(
            kind = VerdictKind.NOT_VALID,
            headline = headlineFor(VerdictKind.NOT_VALID),
            message = ScanStrings.MESSAGE_NOT_A_TICKET_CODE,
            isOffline = isOffline,
        )

        /** Seat labels for reserved seating, else the ticket count, else null. */
        fun seatsLine(seating: String?, seats: List<String>?, ticketCount: Int?): String? {
            val labels = seats?.takeIf { it.isNotEmpty() }?.joinToString(ScanStrings.SEAT_SEPARATOR)
            val count = ticketCount?.let(ScanStrings::ticketCount)
            return if (seating == GENERAL_SEATING) count ?: labels else labels ?: count
        }

        private const val GENERAL_SEATING = "general"
    }
}
