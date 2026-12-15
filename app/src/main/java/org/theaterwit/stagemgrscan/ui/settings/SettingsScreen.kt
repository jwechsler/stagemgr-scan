package org.theaterwit.stagemgrscan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.theaterwit.stagemgrscan.R
import org.theaterwit.stagemgrscan.sync.DoorListSyncResult
import org.theaterwit.stagemgrscan.sync.UploadFailure
import org.theaterwit.stagemgrscan.ui.common.BigButton

/** Button handlers for [SettingsScreen]. */
data class SettingsCallbacks(
    val onUploadNow: () -> Unit,
    val onRefreshDoorList: () -> Unit,
    val onRequestUnpair: () -> Unit,
    val onCancelUnpair: () -> Unit,
    val onConfirmUnpair: () -> Unit,
    val onBack: () -> Unit,
)

@Composable
fun SettingsScreen(state: SettingsUiState, callbacks: SettingsCallbacks, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = stringResource(R.string.settings), style = MaterialTheme.typography.headlineLarge)
        Fact(stringResource(R.string.settings_server), state.server.orEmpty())
        Fact(stringResource(R.string.settings_device_name), state.deviceName.orEmpty())
        // Read-only: an administrator assigns the venue in Stagemgr.
        Fact(stringResource(R.string.settings_venue), state.venueName ?: stringResource(R.string.settings_all_venues))
        Fact(stringResource(R.string.settings_app_version), state.appVersion)

        BigButton(stringResource(R.string.settings_upload_now), callbacks.onUploadNow, isEnabled = !state.isBusy)
        BigButton(stringResource(R.string.settings_refresh_door_list), callbacks.onRefreshDoorList, isEnabled = !state.isBusy)
        if (state.isBusy) CircularProgressIndicator()
        state.message?.let { Text(text = messageText(it), style = MaterialTheme.typography.bodyLarge) }

        BigButton(stringResource(R.string.back_to_scanning), callbacks.onBack, isProminent = false)
        BigButton(stringResource(R.string.settings_unpair), callbacks.onRequestUnpair, isProminent = false, isEnabled = !state.isBusy)
    }
    if (state.isConfirmingUnpair) UnpairDialog(state.queuedScanCount, callbacks)
}

@Composable
private fun Fact(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Text(text = value, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun UnpairDialog(queuedScanCount: Int, callbacks: SettingsCallbacks) {
    AlertDialog(
        onDismissRequest = callbacks.onCancelUnpair,
        title = { Text(stringResource(R.string.unpair_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.unpair_confirm_body), style = MaterialTheme.typography.bodyLarge)
                if (queuedScanCount > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.unpair_confirm_waiting, queuedScanCount, queuedScanCount),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = callbacks.onConfirmUnpair) { Text(stringResource(R.string.unpair_confirm_yes)) } },
        dismissButton = { TextButton(onClick = callbacks.onCancelUnpair) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun messageText(message: SettingsMessage): String = when (message) {
    is SettingsMessage.Uploaded -> {
        val summary = message.summary
        val upload = summary.failure?.let { failureText(it, summary.stillWaiting) }
            ?: stringResource(R.string.upload_summary, summary.uploaded, summary.conflicts, summary.stillWaiting)
        listOfNotNull(upload, message.doorList?.let { doorListText(it) }).joinToString("\n")
    }
    is SettingsMessage.DoorListRefreshed -> doorListText(message.result)
    SettingsMessage.Failed -> stringResource(R.string.settings_storage_failed)
}

@Composable
private fun failureText(failure: UploadFailure, stillWaiting: Int): String = when (failure) {
    UploadFailure.UNAUTHORIZED -> stringResource(R.string.upload_failed_unpaired)
    UploadFailure.UNREACHABLE -> stringResource(R.string.upload_failed_unreachable, stillWaiting)
    UploadFailure.RATE_LIMITED, UploadFailure.SERVER_ERROR -> stringResource(R.string.upload_failed_busy, stillWaiting)
    UploadFailure.REJECTED -> stringResource(R.string.upload_failed_rejected, stillWaiting)
}

@Composable
private fun doorListText(result: DoorListSyncResult): String = when (result) {
    is DoorListSyncResult.Synced -> pluralStringResource(R.plurals.door_list_synced, result.ticketCount, result.ticketCount)
    DoorListSyncResult.Unauthorized -> stringResource(R.string.upload_failed_unpaired)
    DoorListSyncResult.Unreachable -> stringResource(R.string.door_list_unreachable)
    is DoorListSyncResult.Failed -> result.message
}
