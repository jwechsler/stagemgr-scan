package org.theaterwit.stagemgrscan.sync

import org.theaterwit.stagemgrscan.scan.VerdictColour
import org.theaterwit.stagemgrscan.scan.VerdictKind

/** When an uploaded offline scan is shown as "Server disagreed" in Recent scans. */
object UploadConflict {
    /**
     * True when the server's verdict differs from the one the phone showed in a way that matters
     * at the door. Two different red verdicts are not a conflict: the usher turned the patron
     * away either way (the phone said the code is not on today's list, the server says it is a
     * ticket for another venue). Any other difference is one, green against yellow included.
     */
    fun isConflict(phoneKind: VerdictKind, serverKind: VerdictKind): Boolean {
        if (phoneKind == serverKind) return false
        val isBothRed = phoneKind.colour == VerdictColour.RED && serverKind.colour == VerdictColour.RED
        return !isBothRed
    }
}
