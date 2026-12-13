package org.theaterwit.stagemgrscan.api

import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * The boundary between the wire's ISO 8601 strings and java.time. The server sends
 * every time with a UTC offset and refuses a `scanned_at` without one.
 */
object WireTime {
    private val FORMAT: DateTimeFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    /** The time for a request body, always with its offset (`Z` or `±hh:mm`). */
    fun format(time: OffsetDateTime): String = time.format(FORMAT)

    /**
     * The parsed time, or null when [text] is null or not an ISO 8601 time with an
     * offset. Callers decide what an unreadable time means for them.
     */
    fun parseOrNull(text: String?): OffsetDateTime? {
        if (text == null) return null
        return try {
            OffsetDateTime.parse(text, FORMAT)
        } catch (_: DateTimeParseException) {
            null
        }
    }
}
