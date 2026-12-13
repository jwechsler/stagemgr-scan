package org.theaterwit.stagemgrscan.scan

import org.theaterwit.stagemgrscan.api.ScanOutcome
import org.theaterwit.stagemgrscan.api.ScanResults
import org.theaterwit.stagemgrscan.api.WireTime

/** Maps the server's scan outcome body to the display model. */
object OutcomeMapper {
    /**
     * A [ScanVerdict] for [outcome]. A `result` this app does not know (a newer server)
     * becomes red "send to box office" with the server's message, never a crash.
     * [isOffline] marks outcomes of uploaded offline scans.
     */
    fun toVerdict(outcome: ScanOutcome, isOffline: Boolean = false): ScanVerdict {
        val kind = kindFor(outcome.result)
        return ScanVerdict(
            kind = kind,
            headline = ScanVerdict.headlineFor(kind),
            message = outcome.message?.takeIf { it.isNotBlank() } ?: defaultMessage(kind),
            holderName = outcome.holderName,
            seatsLine = ScanVerdict.seatsLine(outcome.seating, outcome.seats, outcome.ticketCount),
            production = outcome.production,
            performanceAt = WireTime.parseOrNull(outcome.performanceAt),
            firstAdmitted = firstAdmission(outcome),
            isOffline = isOffline,
        )
    }

    /** The kind for a wire `result`; unknown values are red [VerdictKind.SEE_BOX_OFFICE]. */
    fun kindFor(result: String): VerdictKind = when (result) {
        ScanResults.ADMITTED -> VerdictKind.ADMITTED
        ScanResults.ALREADY_ADMITTED -> VerdictKind.ALREADY_ADMITTED
        ScanResults.WRONG_PERFORMANCE -> VerdictKind.WRONG_PERFORMANCE
        ScanResults.SEE_BOX_OFFICE -> VerdictKind.SEE_BOX_OFFICE
        ScanResults.NOT_VALID -> VerdictKind.NOT_VALID
        else -> VerdictKind.SEE_BOX_OFFICE
    }

    internal fun defaultMessage(kind: VerdictKind): String = when (kind) {
        VerdictKind.ADMITTED -> ScanStrings.MESSAGE_ADMITTED
        VerdictKind.ALREADY_ADMITTED -> ScanStrings.MESSAGE_ALREADY_ADMITTED
        VerdictKind.WRONG_PERFORMANCE -> ScanStrings.MESSAGE_WRONG_PERFORMANCE
        VerdictKind.SEE_BOX_OFFICE -> ScanStrings.MESSAGE_SEE_BOX_OFFICE
        VerdictKind.NOT_VALID -> ScanStrings.MESSAGE_NOT_VALID
    }

    private fun firstAdmission(outcome: ScanOutcome): FirstAdmission? {
        val at = WireTime.parseOrNull(outcome.firstAdmittedAt)
        if (at == null && outcome.firstAdmittedVia == null && outcome.firstAdmittedBy == null) return null
        return FirstAdmission(at = at, via = outcome.firstAdmittedVia, by = outcome.firstAdmittedBy)
    }
}
