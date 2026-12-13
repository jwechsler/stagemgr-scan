package org.theaterwit.stagemgrscan.ui.result

import org.theaterwit.stagemgrscan.scan.ScanVerdict
import org.theaterwit.stagemgrscan.scan.VerdictColour
import org.theaterwit.stagemgrscan.scan.VerdictKind
import org.theaterwit.stagemgrscan.ui.common.DisplayTime

/** How an already-admitted order first got in. Times are already formatted. */
sealed interface FirstAdmittedLine {
    /** "Printed at box office". */
    data object Paper : FirstAdmittedLine

    /** "Scanned 7:12 PM, Lobby phone 1"; at least one of [time] and [deviceName] is set. */
    data class Scanned(val time: String?, val deviceName: String?) : FirstAdmittedLine
}

/** Everything the result screen shows, ready to draw. Null fields are left off the screen. */
data class ResultUiState(
    val colour: VerdictColour,
    val headline: String,
    val holderName: String?,
    val seatsLine: String?,
    val production: String?,
    val performanceTime: String?,
    /** The verdict's message, only when it says more than the headline. */
    val message: String?,
    val firstAdmitted: FirstAdmittedLine?,
    /** Set when the answer came from the door list: the scans now waiting to upload. */
    val offlineWaitingCount: Int?,
)

/** Turns a [ScanVerdict] into [ResultUiState]. Plain Kotlin, so it is tested on the JVM. */
class ResultPresenter(private val time: DisplayTime) {
    fun present(verdict: ScanVerdict, queuedScanCount: Int): ResultUiState = ResultUiState(
        colour = verdict.colour,
        headline = verdict.headline,
        holderName = verdict.holderName?.takeIf { it.isNotBlank() },
        seatsLine = verdict.seatsLine?.takeIf { it.isNotBlank() },
        production = verdict.production?.takeIf { it.isNotBlank() },
        performanceTime = verdict.performanceAt?.let(time::performance),
        message = verdict.message.takeIf { it.isNotBlank() && !it.trim().equals(verdict.headline.trim(), ignoreCase = true) },
        firstAdmitted = firstAdmitted(verdict),
        offlineWaitingCount = if (verdict.isOffline) queuedScanCount else null,
    )

    private fun firstAdmitted(verdict: ScanVerdict): FirstAdmittedLine? {
        if (verdict.kind != VerdictKind.ALREADY_ADMITTED) return null
        val first = verdict.firstAdmitted ?: return null
        if (first.via == VIA_PAPER) return FirstAdmittedLine.Paper
        val at = first.at?.let(time::clock)
        val by = first.by?.takeIf { it.isNotBlank() }
        return if (at == null && by == null) null else FirstAdmittedLine.Scanned(at, by)
    }

    private companion object {
        /** The scanner API's `first_admitted.via` for a ticket printed at the box office. */
        const val VIA_PAPER = "paper"
    }
}
