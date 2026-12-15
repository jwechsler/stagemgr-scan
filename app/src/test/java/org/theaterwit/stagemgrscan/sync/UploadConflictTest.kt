package org.theaterwit.stagemgrscan.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.theaterwit.stagemgrscan.scan.VerdictColour
import org.theaterwit.stagemgrscan.scan.VerdictKind

class UploadConflictTest {
    private val green = VerdictKind.entries.filter { it.colour == VerdictColour.GREEN }
    private val yellow = VerdictKind.entries.filter { it.colour == VerdictColour.YELLOW }
    private val red = VerdictKind.entries.filter { it.colour == VerdictColour.RED }

    /** Every pairing of [these] with [those], each way round. */
    private fun pairs(these: List<VerdictKind>, those: List<VerdictKind>): List<Pair<VerdictKind, VerdictKind>> =
        these.flatMap { a -> those.flatMap { b -> listOf(a to b, b to a) } }

    private fun isConflict(pair: Pair<VerdictKind, VerdictKind>) =
        UploadConflict.isConflict(phoneKind = pair.first, serverKind = pair.second)

    @Test
    fun `the same kind is never a conflict`() {
        VerdictKind.entries.forEach { assertFalse("$it", isConflict(it to it)) }
    }

    @Test
    fun `two different red kinds are not a conflict`() {
        assertTrue("the rule needs more than one red kind to mean anything", red.size > 1)
        pairs(red, red).forEach { assertFalse("$it", isConflict(it)) }
        assertFalse(isConflict(VerdictKind.NOT_VALID to VerdictKind.WRONG_PERFORMANCE))
    }

    @Test
    fun `green against yellow is a conflict`() {
        pairs(green, yellow).forEach { assertTrue("$it", isConflict(it)) }
    }

    @Test
    fun `green against red is a conflict`() {
        pairs(green, red).forEach { assertTrue("$it", isConflict(it)) }
    }

    @Test
    fun `yellow against red is a conflict`() {
        pairs(yellow, red).forEach { assertTrue("$it", isConflict(it)) }
    }
}
