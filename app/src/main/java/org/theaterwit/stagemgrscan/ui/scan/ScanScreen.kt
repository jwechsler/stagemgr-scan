package org.theaterwit.stagemgrscan.ui.scan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.theaterwit.stagemgrscan.R
import org.theaterwit.stagemgrscan.camera.CameraPermissionGate
import org.theaterwit.stagemgrscan.camera.QrCameraView
import org.theaterwit.stagemgrscan.ui.common.BigButton
import org.theaterwit.stagemgrscan.ui.result.ResultScreen

/** Share of the preview's width the framing square takes. */
private const val FRAME_WIDTH_FRACTION = 0.7f
private val FRAME_STROKE = 4.dp

@Composable
fun ScanScreen(
    state: ScanUiState,
    onQr: (String) -> Unit,
    onDismissResult: () -> Unit,
    onHasFlash: (Boolean) -> Unit,
    onToggleTorch: () -> Unit,
    onOpenRecent: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    KeepScreenOn()
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ScanHeader(state.header)
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CameraPermissionGate {
                    // The camera keeps running under a result so the next scan starts at once.
                    QrCameraView(
                        onQr = onQr,
                        modifier = Modifier.fillMaxSize(),
                        isTorchOn = state.isTorchOn,
                        onHasFlash = onHasFlash,
                    )
                    FramingGuide()
                    if (state.isChecking) CircularProgressIndicator()
                }
            }
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.hasFlash) {
                    BigButton(
                        label = stringResource(if (state.isTorchOn) R.string.torch_off else R.string.torch_on),
                        onClick = onToggleTorch,
                        isProminent = false,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BigButton(label = stringResource(R.string.recent_scans), onClick = onOpenRecent, modifier = Modifier.weight(1f))
                    BigButton(label = stringResource(R.string.settings), onClick = onOpenSettings, modifier = Modifier.weight(1f))
                }
            }
        }
        state.result?.let { ResultScreen(state = it, onDismiss = onDismissResult) }
    }
}

/** A white square showing where to hold the code. Drawn only; it does not limit where codes are found. */
@Composable
private fun FramingGuide() {
    Box(
        modifier = Modifier
            .fillMaxWidth(FRAME_WIDTH_FRACTION)
            .aspectRatio(1f)
            .border(BorderStroke(FRAME_STROKE, Color.White), RoundedCornerShape(16.dp)),
    )
}

/** The display stays on while scanning, so an usher between patrons need not unlock the phone. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
