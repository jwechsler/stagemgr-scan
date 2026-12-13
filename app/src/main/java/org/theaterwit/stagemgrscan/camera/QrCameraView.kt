package org.theaterwit.stagemgrscan.camera

import android.util.Log
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.InitializationException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.awaitCancellation
import org.theaterwit.stagemgrscan.R
import java.util.concurrent.Executors

private const val LOG_TAG = "StagemgrScanCamera"

/**
 * The back camera's live picture, reporting each QR code it sees through [onQr] (main thread,
 * every frame that holds one: the caller filters repeats). Call only once the camera permission
 * is granted.
 *
 * The camera is tied to the screen's lifecycle: it closes when the app goes to the background
 * or this view leaves the screen, and reopens on return.
 *
 * @param isTorchOn the flashlight; ignored when the camera has none.
 * @param onHasFlash told once the camera opens whether it has a flashlight.
 */
@Composable
fun QrCameraView(
    onQr: (String) -> Unit,
    modifier: Modifier = Modifier,
    isTorchOn: Boolean = false,
    onHasFlash: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val currentOnQr by rememberUpdatedState(onQr)
    val currentOnHasFlash by rememberUpdatedState(onHasFlash)
    var surfaceRequest by remember { mutableStateOf<SurfaceRequest?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var hasFailed by remember { mutableStateOf(false) }

    LaunchedEffect(lifecycleOwner) {
        val preview = Preview.Builder().build().apply { setSurfaceProvider { request -> surfaceRequest = request } }
        val analyzer = QrAnalyzer { text -> currentOnQr(text) }
        val executor = Executors.newSingleThreadExecutor()
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .apply { setAnalyzer(executor, analyzer) }
        var provider: ProcessCameraProvider? = null
        try {
            provider = ProcessCameraProvider.awaitInstance(context)
            val bound = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            camera = bound
            currentOnHasFlash(bound.cameraInfo.hasFlashUnit())
            awaitCancellation()
        } catch (e: InitializationException) {
            hasFailed = cameraFailed(e)
        } catch (e: IllegalStateException) {
            hasFailed = cameraFailed(e)
        } catch (e: IllegalArgumentException) {
            hasFailed = cameraFailed(e)
        } finally {
            provider?.unbind(preview, analysis)
            analysis.clearAnalyzer()
            analyzer.close()
            executor.shutdown()
            camera = null
        }
    }

    // The torch goes off whenever the camera closes, so apply it again each time the screen resumes.
    LaunchedEffect(camera, isTorchOn, lifecycleState) {
        val current = camera ?: return@LaunchedEffect
        if (lifecycleState == Lifecycle.State.RESUMED && current.cameraInfo.hasFlashUnit()) {
            current.cameraControl.enableTorch(isTorchOn)
        }
    }

    Box(modifier = modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        val request = surfaceRequest
        when {
            hasFailed -> Text(
                text = stringResource(R.string.camera_failed),
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
            request != null -> CameraXViewfinder(surfaceRequest = request, modifier = Modifier.fillMaxSize())
        }
    }
}

private fun cameraFailed(e: Exception): Boolean {
    Log.e(LOG_TAG, "Camera could not start", e)
    return true
}
