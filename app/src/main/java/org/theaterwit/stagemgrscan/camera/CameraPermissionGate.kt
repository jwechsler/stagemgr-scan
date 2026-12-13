package org.theaterwit.stagemgrscan.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import org.theaterwit.stagemgrscan.R
import org.theaterwit.stagemgrscan.ui.common.BigButton

/**
 * Shows [content] once the camera permission is granted. Before that it explains why the app
 * needs the camera and asks; if the usher has refused for good, it says how to turn the
 * permission on and opens this app's page in Settings. Rechecks each time the app comes back
 * to the front (for example from Settings).
 */
@Composable
fun CameraPermissionGate(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var hasAsked by rememberSaveable { mutableStateOf(false) }
    // Bumped on resume and after Android's answer, so the status below is read again.
    var recheck by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasAsked = true
        recheck++
    }
    LifecycleResumeEffect(Unit) {
        recheck++
        onPauseOrDispose { }
    }

    val status = remember(recheck, hasAsked) { readStatus(context, hasAsked) }
    when (status) {
        CameraPermissionStatus.GRANTED -> content()
        CameraPermissionStatus.CAN_ASK -> PermissionMessage(
            message = stringResource(R.string.camera_permission_explain),
            buttonLabel = stringResource(R.string.camera_permission_allow),
            onClick = { launcher.launch(Manifest.permission.CAMERA) },
            modifier = modifier,
        )
        CameraPermissionStatus.BLOCKED -> PermissionMessage(
            message = stringResource(R.string.camera_permission_blocked),
            buttonLabel = stringResource(R.string.camera_permission_open_settings),
            onClick = { openAppSettings(context) },
            modifier = modifier,
        )
    }
}

@Composable
private fun PermissionMessage(message: String, buttonLabel: String, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        BigButton(label = buttonLabel, onClick = onClick)
    }
}

private fun readStatus(context: Context, hasAsked: Boolean): CameraPermissionStatus {
    val isGranted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val activity = context.findActivity()
    val shouldShowRationale = activity != null &&
        ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    return CameraPermissionStatus.from(isGranted, hasAsked, shouldShowRationale)
}

/** Opens Settings at this app's own page, where Permissions → Camera can be switched on. */
private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
