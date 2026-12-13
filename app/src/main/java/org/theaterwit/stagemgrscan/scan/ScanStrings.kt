package org.theaterwit.stagemgrscan.scan

/**
 * User-visible text produced by the scan layer. Generic wording: the server supplies
 * anything house-specific. The UI task may move these to string resources.
 */
object ScanStrings {
    const val HEADLINE_ADMITTED = "Admitted"
    const val HEADLINE_ALREADY_ADMITTED = "Already admitted"
    const val HEADLINE_WRONG_PERFORMANCE = "Wrong performance"
    const val HEADLINE_SEE_BOX_OFFICE = "Send to box office"
    const val HEADLINE_NOT_VALID = "Not a valid ticket"

    const val MESSAGE_ADMITTED = "Admitted"
    const val MESSAGE_ALREADY_ADMITTED = "Already admitted"
    const val MESSAGE_WRONG_PERFORMANCE = "Ticket is for another performance"
    const val MESSAGE_SEE_BOX_OFFICE = "Send to box office"
    const val MESSAGE_NOT_VALID = "Not a valid ticket"
    const val MESSAGE_ALREADY_SCANNED_HERE = "Already scanned on this phone"
    const val MESSAGE_NOT_ON_LIST = "Not on today's list"
    const val MESSAGE_NOT_A_TICKET_CODE = "This code is not a ticket"
    const val MESSAGE_NO_DOOR_LIST =
        "This phone has no door list and cannot check tickets offline. Send the patron to the box office."
    const val MESSAGE_UNKNOWN_PERFORMANCE_TIME =
        "The door list has no readable time for this ticket's performance. Send the patron to the box office."

    /** Joins the wrong-performance message to the ticket's own performance time. */
    fun wrongPerformance(performanceTime: String): String = "$MESSAGE_WRONG_PERFORMANCE: $performanceTime"

    /** General admission seats line. */
    fun ticketCount(count: Int): String = if (count == 1) "1 ticket" else "$count tickets"

    const val SEAT_SEPARATOR = ", "
}
