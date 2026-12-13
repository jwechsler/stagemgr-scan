package org.theaterwit.stagemgrscan.ui.common

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The app's time formats, named once. Times are shown in the phone's own zone, which at the
 * door is the theater's. English month and day names to match the rest of the app's wording.
 */
class DisplayTime(private val zone: ZoneId) {
    /** "7:02 PM": scan times, list age, first admission. */
    fun clock(at: Instant): String = HOUR_MIN.format(at.atZone(zone))

    fun clock(at: OffsetDateTime): String = clock(at.toInstant())

    /** "Sat Dec 12, 7:30 PM": a performance, which may be another day's. */
    fun performance(at: OffsetDateTime): String = PERFORMANCE.format(at.atZoneSameInstant(zone))

    companion object {
        /**
         * "Wed Feb 17, 1:00 PM": a development server's pretend time, in the offset the server
         * sent rather than the phone's zone, so it reads exactly as the server set it.
         */
        fun testClock(at: OffsetDateTime): String = TEST_CLOCK.format(at)

        val HOUR_MIN: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        val PERFORMANCE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", Locale.US)
        val TEST_CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", Locale.US)
    }
}
