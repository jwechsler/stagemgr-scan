package org.theaterwit.stagemgrscan.ui.pair

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.theaterwit.stagemgrscan.R
import org.theaterwit.stagemgrscan.camera.CameraPermissionGate
import org.theaterwit.stagemgrscan.camera.QrCameraView
import org.theaterwit.stagemgrscan.ui.common.BigButton
import org.theaterwit.stagemgrscan.ui.theme.WarningColour

private val PROGRESS_SIZE = 72.dp

@Composable
fun PairScreen(
    state: PairUiState,
    showUnpairedNotice: Boolean,
    onQr: (String) -> Unit,
    onTryAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (showUnpairedNotice) {
            Text(
                text = stringResource(R.string.pair_unpaired_notice),
                color = WarningColour,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Text(text = stringResource(R.string.pair_instruction), style = MaterialTheme.typography.headlineMedium)
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            when (state) {
                PairUiState.Scanning -> CameraPermissionGate {
                    QrCameraView(onQr = onQr, modifier = Modifier.fillMaxSize())
                }
                PairUiState.Pairing -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(PROGRESS_SIZE))
                    Text(text = stringResource(R.string.pair_in_progress), style = MaterialTheme.typography.titleLarge)
                }
                is PairUiState.Failed -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                    BigButton(label = stringResource(R.string.try_again), onClick = onTryAgain)
                }
            }
        }
    }
}
