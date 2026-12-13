package org.theaterwit.stagemgrscan.ui.recent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.theaterwit.stagemgrscan.R
import org.theaterwit.stagemgrscan.ui.common.BigButton
import org.theaterwit.stagemgrscan.ui.theme.VerdictColours
import org.theaterwit.stagemgrscan.ui.theme.WarningColour

private val DOT_SIZE = 24.dp

@Composable
fun RecentScreen(state: RecentUiState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text = stringResource(R.string.recent_scans), style = MaterialTheme.typography.headlineLarge)
        if (!state.isLoading && state.rows.isEmpty()) {
            Text(text = stringResource(R.string.recent_none), style = MaterialTheme.typography.bodyLarge)
        }
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(state.rows, key = RecentRowUi::id) { row ->
                RecentRow(row)
                HorizontalDivider()
            }
        }
        BigButton(label = stringResource(R.string.back_to_scanning), onClick = onBack)
    }
}

@Composable
private fun RecentRow(row: RecentRowUi) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Spacer(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(DOT_SIZE)
                .clip(CircleShape)
                .background(VerdictColours.background(row.colour)),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = "${row.time}  ${row.headline}", style = MaterialTheme.typography.titleLarge)
            row.holderName?.let { Text(text = it, style = MaterialTheme.typography.bodyLarge) }
            row.seatsLine?.let { Text(text = it, style = MaterialTheme.typography.bodyLarge) }
            row.upload?.let { UploadText(it) }
        }
    }
}

@Composable
private fun UploadText(label: UploadLabel) {
    val (text, isHighlighted) = when (label) {
        UploadLabel.Waiting -> stringResource(R.string.upload_waiting) to false
        UploadLabel.Uploaded -> stringResource(R.string.upload_done) to false
        is UploadLabel.Disagreed -> stringResource(R.string.upload_disagreed, label.serverHeadline) to true
        is UploadLabel.Refused ->
            (label.reason?.let { stringResource(R.string.upload_refused_because, it) } ?: stringResource(R.string.upload_refused)) to true
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = if (isHighlighted) WarningColour else MaterialTheme.colorScheme.onBackground,
    )
}
