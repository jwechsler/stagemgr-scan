package org.theaterwit.stagemgrscan.ui.pair

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.theaterwit.stagemgrscan.R
import org.theaterwit.stagemgrscan.ui.common.BigButton
import org.theaterwit.stagemgrscan.ui.theme.VerdictColours
import org.theaterwit.stagemgrscan.ui.theme.WarningColour

private val MARK_SIZE = 140.dp
private const val CHECK_STROKE_FRACTION = 0.09f

/** Shown right after pairing, until the usher taps Start scanning. */
@Composable
fun PairedScreen(state: PairedUiState, onStartScanning: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Spacer(modifier = Modifier.weight(1f))
        val markLabel = stringResource(R.string.paired_title)
        SuccessMark(modifier = Modifier.size(MARK_SIZE).semantics { contentDescription = markLabel })
        Text(
            text = stringResource(R.string.paired_title),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (state.deviceName.isNotEmpty()) {
            Text(
                text = stringResource(R.string.paired_device_name, state.deviceName),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
        }
        state.venueName?.let {
            Text(
                text = stringResource(R.string.paired_venue, it),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
        }
        if (state.server.isNotEmpty()) {
            Text(
                text = state.server,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center,
            )
        }
        DoorListLine(state.doorList)
        state.testClock?.let {
            Text(
                text = stringResource(R.string.test_clock, it),
                style = MaterialTheme.typography.bodyLarge,
                color = WarningColour,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        BigButton(
            label = stringResource(R.string.paired_start_scanning),
            onClick = onStartScanning,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DoorListLine(doorList: FirstDoorList) {
    val (text, colour) = when (doorList) {
        FirstDoorList.Loading -> stringResource(R.string.paired_door_list_loading) to MaterialTheme.colorScheme.onBackground
        is FirstDoorList.Ready -> doorListReady(doorList.ticketCount) to MaterialTheme.colorScheme.onBackground
        FirstDoorList.Failed -> stringResource(R.string.paired_door_list_failed) to WarningColour
    }
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = colour, textAlign = TextAlign.Center)
}

@Composable
private fun doorListReady(ticketCount: Int): String =
    if (ticketCount == 0) {
        stringResource(R.string.paired_door_list_empty)
    } else {
        pluralStringResource(R.plurals.paired_door_list_ready, ticketCount, ticketCount)
    }

/** A green disc with a white tick: the same green as an admitted ticket. */
@Composable
private fun SuccessMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawCircle(color = VerdictColours.GREEN)
        val w = size.width
        val h = size.height
        val tick = Path().apply {
            moveTo(w * 0.28f, h * 0.52f)
            lineTo(w * 0.44f, h * 0.68f)
            lineTo(w * 0.73f, h * 0.36f)
        }
        drawPath(
            path = tick,
            color = Color.White,
            style = Stroke(width = w * CHECK_STROKE_FRACTION, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
