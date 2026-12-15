package org.theaterwit.stagemgrscan.ui.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.theaterwit.stagemgrscan.R
import org.theaterwit.stagemgrscan.ui.theme.WarningColour

private val ONLINE_COLOUR = Color(0xFF69F0AE)

/** Connection, device name, the device's venue, upload queue and door list age, always on screen while scanning. */
@Composable
fun ScanHeader(header: ScanHeaderUi, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = stringResource(if (header.isOnline) R.string.header_online else R.string.header_offline),
                color = if (header.isOnline) ONLINE_COLOUR else WarningColour,
                style = MaterialTheme.typography.titleLarge,
            )
            header.deviceName?.let {
                Text(text = it, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            }
        }
        header.venueName?.let {
            Text(text = stringResource(R.string.header_venue, it), style = MaterialTheme.typography.titleLarge)
        }
        if (header.queuedScanCount > 0) {
            Text(
                text = pluralStringResource(R.plurals.header_waiting, header.queuedScanCount, header.queuedScanCount),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        val listUpdated = header.listUpdatedAt
        if (listUpdated != null) {
            Text(text = stringResource(R.string.header_list_updated, listUpdated), style = MaterialTheme.typography.bodyLarge)
        } else {
            Text(text = stringResource(R.string.header_no_door_list), color = WarningColour, style = MaterialTheme.typography.bodyLarge)
        }
        header.testClock?.let {
            Text(text = stringResource(R.string.test_clock, it), color = WarningColour, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
