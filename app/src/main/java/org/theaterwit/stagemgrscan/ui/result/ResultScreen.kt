package org.theaterwit.stagemgrscan.ui.result

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import org.theaterwit.stagemgrscan.R
import org.theaterwit.stagemgrscan.ui.theme.VerdictColours

/** The full-screen green / yellow / red answer. A tap anywhere calls [onDismiss]. */
@Composable
fun ResultScreen(state: ResultUiState, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val textColour = VerdictColours.text(state.colour)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VerdictColours.background(state.colour))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Line(state.headline, MaterialTheme.typography.displayLarge, textColour)
        state.holderName?.let { Line(it, MaterialTheme.typography.headlineLarge, textColour) }
        state.seatsLine?.let { Line(it, MaterialTheme.typography.headlineLarge, textColour) }
        state.production?.let { Line(it, MaterialTheme.typography.headlineMedium, textColour) }
        state.performanceTime?.let { Line(it, MaterialTheme.typography.headlineMedium, textColour) }
        state.message?.let { Line(it, MaterialTheme.typography.titleLarge, textColour) }
        state.firstAdmitted?.let { Line(firstAdmittedText(it), MaterialTheme.typography.titleLarge, textColour) }
        state.offlineWaitingCount?.let { count ->
            Line(pluralStringResource(R.plurals.result_offline, count, count), MaterialTheme.typography.titleLarge, textColour)
        }
        Line(stringResource(R.string.result_tap_to_continue), MaterialTheme.typography.bodyLarge, textColour)
    }
}

@Composable
private fun firstAdmittedText(line: FirstAdmittedLine): String = when (line) {
    FirstAdmittedLine.Paper -> stringResource(R.string.first_admitted_paper)
    is FirstAdmittedLine.Scanned -> when {
        line.time != null && line.deviceName != null ->
            stringResource(R.string.first_admitted_scanned_at_by, line.time, line.deviceName)
        line.time != null -> stringResource(R.string.first_admitted_scanned_at, line.time)
        else -> stringResource(R.string.first_admitted_scanned_by, line.deviceName.orEmpty())
    }
}

@Composable
private fun Line(text: String, style: TextStyle, colour: Color) {
    Text(text = text, style = style, color = colour)
}
