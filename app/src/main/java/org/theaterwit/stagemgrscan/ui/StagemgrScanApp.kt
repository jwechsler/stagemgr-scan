package org.theaterwit.stagemgrscan.ui

import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.theaterwit.stagemgrscan.AppContainer
import org.theaterwit.stagemgrscan.ui.common.DisplayTime
import org.theaterwit.stagemgrscan.ui.pair.PairScreen
import org.theaterwit.stagemgrscan.ui.pair.PairViewModel
import org.theaterwit.stagemgrscan.ui.pair.PairedScreen
import org.theaterwit.stagemgrscan.ui.pair.PairedViewModel
import org.theaterwit.stagemgrscan.ui.recent.RecentScreen
import org.theaterwit.stagemgrscan.ui.recent.RecentViewModel
import org.theaterwit.stagemgrscan.ui.result.AndroidResultFeedback
import org.theaterwit.stagemgrscan.ui.result.ResultPresenter
import org.theaterwit.stagemgrscan.ui.scan.ScanScreen
import org.theaterwit.stagemgrscan.ui.scan.ScanSources
import org.theaterwit.stagemgrscan.ui.scan.ScanViewModel
import org.theaterwit.stagemgrscan.ui.settings.SettingsActions
import org.theaterwit.stagemgrscan.ui.settings.SettingsCallbacks
import org.theaterwit.stagemgrscan.ui.settings.SettingsScreen
import org.theaterwit.stagemgrscan.ui.settings.SettingsViewModel

/**
 * The whole app: one screen at a time, chosen by [AppViewModel]. Each screen's ViewModel is
 * built here from the [container]; the screens themselves only draw state and report taps.
 */
@Composable
fun StagemgrScanApp(container: AppContainer) {
    val app: AppViewModel = viewModel { AppViewModel(container.pairingState) }
    val nav by app.nav.collectAsStateWithLifecycle()
    BackHandler(enabled = Navigator.back(nav) != null) { app.back() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            when (nav.destination) {
                Destination.PAIR -> PairRoute(container, nav.showUnpairedNotice)
                Destination.PAIRED -> PairedRoute(container, onStartScanning = app::startScanning)
                Destination.SCAN -> ScanRoute(container, onOpen = app::open)
                Destination.RECENT -> RecentRoute(container, onBack = { app.back() })
                Destination.SETTINGS -> SettingsRoute(container, onBack = { app.back() })
            }
        }
    }
}

@Composable
private fun PairRoute(container: AppContainer, showUnpairedNotice: Boolean) {
    val vm: PairViewModel = viewModel { PairViewModel(container.pairingService::pair) }
    val state by vm.state.collectAsStateWithLifecycle()
    PairScreen(state = state, showUnpairedNotice = showUnpairedNotice, onQr = vm::onQr, onTryAgain = vm::tryAgain)
}

@Composable
private fun PairedRoute(container: AppContainer, onStartScanning: () -> Unit) {
    val vm: PairedViewModel = viewModel {
        PairedViewModel(
            container.pairingState,
            container.doorListSync.latestResult,
            container.connectivity.isOnline,
            container.doorListPretendTime,
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    PairedScreen(state = state, onStartScanning = onStartScanning)
}

@Composable
private fun ScanRoute(container: AppContainer, onOpen: (Destination) -> Unit) {
    val context = LocalContext.current.applicationContext
    val vm: ScanViewModel = viewModel {
        val time = DisplayTime(container.clock.zone)
        ScanViewModel(
            scan = container.scanService::scan,
            sources = ScanSources(
                isOnline = container.connectivity.isOnline,
                queuedScanCount = container.queuedScanCount,
                lastDoorListSync = container.lastDoorListSync,
                pairingState = container.pairingState,
                doorListPretendTime = container.doorListPretendTime,
            ),
            presenter = ResultPresenter(time),
            time = time,
            feedback = AndroidResultFeedback(context),
            nowMillis = SystemClock::elapsedRealtime,
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    ScanScreen(
        state = state,
        onQr = vm::onQr,
        onDismissResult = vm::dismiss,
        onHasFlash = vm::onCameraHasFlash,
        onToggleTorch = vm::toggleTorch,
        onOpenRecent = { onOpen(Destination.RECENT) },
        onOpenSettings = { onOpen(Destination.SETTINGS) },
    )
}

@Composable
private fun RecentRoute(container: AppContainer, onBack: () -> Unit) {
    val vm: RecentViewModel = viewModel { RecentViewModel(container.recentScans(), DisplayTime(container.clock.zone)) }
    val state by vm.state.collectAsStateWithLifecycle()
    RecentScreen(state = state, onBack = onBack)
}

@Composable
private fun SettingsRoute(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val vm: SettingsViewModel = viewModel {
        SettingsViewModel(
            pairingState = container.pairingState,
            queuedScanCount = container.queuedScanCount,
            actions = SettingsActions(
                upload = container.queueUploader::upload,
                syncDoorList = container.doorListSync::sync,
                unpair = container.pairingStore::clear,
            ),
            appVersion = appVersion(context),
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    SettingsScreen(
        state = state,
        callbacks = SettingsCallbacks(
            onUploadNow = vm::uploadNow,
            onRefreshDoorList = vm::refreshDoorList,
            onRequestUnpair = vm::requestUnpair,
            onCancelUnpair = vm::cancelUnpair,
            onConfirmUnpair = vm::confirmUnpair,
            onBack = onBack,
        ),
    )
}

/** The versionName from the build file, read from the installed package. */
private fun appVersion(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
} catch (_: PackageManager.NameNotFoundException) {
    ""
}
