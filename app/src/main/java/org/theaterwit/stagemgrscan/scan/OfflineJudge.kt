package org.theaterwit.stagemgrscan.scan

import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Answers a scan from the stored door list when the server cannot be reached, with
 * the server's rules: a ready ticket admits only within the admission window of its
 * own performance's start, before or after. Every verdict is marked offline.
 *
 * A list carrying a pretend time (development servers) is judged as the server judges it:
 * against that pretend time, not the real scan time. See [judgingInstant].
 */
object OfflineJudge {
    /** Same shape as the server's wrong-performance message: `12/13/2026 at 7:30PM`. */
    private val PERFORMANCE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("MM/dd/yyyy 'at' h:mma", Locale.US)

    /** As [judge] for a [TicketCode]; text that is not a ticket code is red without a lookup. */
    fun judge(scannedText: String, doorList: OfflineDoorList?, scannedHere: Set<String>, scannedAt: Instant): ScanVerdict {
        val code = TicketCode.parse(scannedText) ?: return ScanVerdict.notATicketCode(isOffline = true)
        return judge(code, doorList, scannedHere, scannedAt)
    }

    /**
     * @param doorList the stored list, or null when this phone has none.
     * @param scannedHere digests this phone has already admitted while offline.
     *   Only admitted scans belong here; a digest in this set answers "already admitted".
     * @param scannedAt when the usher really scanned; the window is measured from [judgingInstant].
     */
    fun judge(code: TicketCode, doorList: OfflineDoorList?, scannedHere: Set<String>, scannedAt: Instant): ScanVerdict {
        if (doorList == null) return red(VerdictKind.SEE_BOX_OFFICE, ScanStrings.MESSAGE_NO_DOOR_LIST)
        val entry = doorList.find(code.digest) ?: return red(VerdictKind.NOT_VALID, ScanStrings.MESSAGE_NOT_ON_LIST)
        return when (entry.status) {
            EntryStatus.NOT_VALID -> verdict(entry, VerdictKind.NOT_VALID, ScanStrings.MESSAGE_NOT_VALID)
            EntryStatus.SEE_BOX_OFFICE, EntryStatus.UNKNOWN ->
                verdict(entry, VerdictKind.SEE_BOX_OFFICE, ScanStrings.MESSAGE_SEE_BOX_OFFICE)
            EntryStatus.USED -> verdict(entry, VerdictKind.ALREADY_ADMITTED, ScanStrings.MESSAGE_ALREADY_ADMITTED)
            EntryStatus.READY ->
                if (code.digest in scannedHere || entry.tokenDigest in scannedHere) {
                    verdict(entry, VerdictKind.ALREADY_ADMITTED, ScanStrings.MESSAGE_ALREADY_SCANNED_HERE)
                } else {
                    judgeReady(entry, doorList.admissionWindow, judgingInstant(doorList, scannedAt))
                }
        }
    }

    /** The one place that decides which "now" the admission window is measured from. */
    fun judgingInstant(doorList: OfflineDoorList, scannedAt: Instant): Instant =
        doorList.pretendTime?.toInstant() ?: scannedAt

    private fun judgeReady(entry: DoorListEntry, window: Duration, judgedAt: Instant): ScanVerdict {
        val performanceAt = entry.performanceAt
            ?: return verdict(entry, VerdictKind.SEE_BOX_OFFICE, ScanStrings.MESSAGE_UNKNOWN_PERFORMANCE_TIME)
        val distance = Duration.between(performanceAt.toInstant(), judgedAt).abs()
        return if (distance <= window) {
            verdict(entry, VerdictKind.ADMITTED, ScanStrings.MESSAGE_ADMITTED)
        } else {
            val message = ScanStrings.wrongPerformance(performanceAt.format(PERFORMANCE_TIME))
            verdict(entry, VerdictKind.WRONG_PERFORMANCE, message)
        }
    }

    private fun verdict(entry: DoorListEntry, kind: VerdictKind, message: String): ScanVerdict = ScanVerdict(
        kind = kind,
        headline = ScanVerdict.headlineFor(kind),
        message = message,
        holderName = entry.holderName,
        seatsLine = ScanVerdict.seatsLine(entry.seating, entry.seats, entry.ticketCount),
        production = entry.production,
        performanceAt = entry.performanceAt,
        isOffline = true,
    )

    private fun red(kind: VerdictKind, message: String): ScanVerdict = ScanVerdict(
        kind = kind,
        headline = ScanVerdict.headlineFor(kind),
        message = message,
        isOffline = true,
    )
}
