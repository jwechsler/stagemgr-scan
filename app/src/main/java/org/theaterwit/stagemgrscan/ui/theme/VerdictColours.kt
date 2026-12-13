package org.theaterwit.stagemgrscan.ui.theme

import androidx.compose.ui.graphics.Color
import org.theaterwit.stagemgrscan.scan.VerdictColour

/**
 * The three result colours, defined once, each with the text colour that reads on it.
 * Contrast (WCAG): white on green about 7.9:1, black on yellow about 14:1, white on red about 6.6:1.
 */
object VerdictColours {
    val GREEN = Color(0xFF1B5E20)
    val YELLOW = Color(0xFFFFD600)
    val RED = Color(0xFFB71C1C)

    private val LIGHT_TEXT = Color.White
    private val DARK_TEXT = Color.Black

    fun background(colour: VerdictColour): Color = when (colour) {
        VerdictColour.GREEN -> GREEN
        VerdictColour.YELLOW -> YELLOW
        VerdictColour.RED -> RED
    }

    fun text(colour: VerdictColour): Color = when (colour) {
        VerdictColour.GREEN, VerdictColour.RED -> LIGHT_TEXT
        VerdictColour.YELLOW -> DARK_TEXT
    }
}
