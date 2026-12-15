package org.theaterwit.stagemgrscan.ui.scan

import android.database.SQLException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.theaterwit.stagemgrscan.pairing.PairingState
import org.theaterwit.stagemgrscan.scan.ScanFlowResult
import org.theaterwit.stagemgrscan.scan.ScanVerdict
import org.theaterwit.stagemgrscan.scan.ScanStrings
import org.theaterwit.stagemgrscan.scan.VerdictColour
import org.theaterwit.stagemgrscan.scan.VerdictKind
import org.theaterwit.stagemgrscan.ui.common.DisplayTime
import org.theaterwit.stagemgrscan.ui.result.ResultFeedback
import org.theaterwit.stagemgrscan.ui.result.ResultPresenter
import org.theaterwit.stagemgrscan.ui.result.ResultUiState
import java.time.Instant
import java.time.OffsetDateTime

/** The always-visible strip at the top of the Scan screen. */
data class ScanHeaderUi(
    val isOnline: Boolean = true,
    val queuedScanCount: Int = 0,
    /** "7:02 PM", or null when the phone has no door list (shown as a warning). */
    val listUpdatedAt: String? = null,
    val deviceName: String? = null,
    /** The venue this device is assigned to; null when it covers all venues (nothing is shown). */
    val venueName: String? = null,
    /** "Wed Feb 17, 1:00 PM" when the stored door list has a development pretend time; else null. */
    val testClock: String? = null,
)

data class ScanUiState(
    val header: ScanHeaderUi = ScanHeaderUi(),
    /** The full-screen result, or null while the camera is looking. */
    val result: ResultUiState? = null,
    val isChecking: Boolean = false,
    val hasFlash: Boolean = false,
    val isTorchOn: Boolean = false,
)

/** Everything this screen owns itself (the rest comes from app-wide flows). */
private data class LocalState(
    val gate: ScanGate = ScanGate(),
    val currentText: String? = null,
    val verdict: ScanVerdict? = null,
    val hasFlash: Boolean = false,
    val isTorchOn: Boolean = false,
)

/** Inputs the Scan screen reads from the app container. */
data class ScanSources(
    val isOnline: Flow<Boolean>,
    val queuedScanCount: Flow<Int>,
    val lastDoorListSync: Flow<Instant?>,
    val pairingState: Flow<PairingState>,
    /** The stored door list's pretend time (development servers only). */
    val doorListPretendTime: Flow<OffsetDateTime?> = flowOf(null),
)

/**
 * Runs one scan per QR (see [ScanGate]), shows its result, plays its sound, and dismisses
 * green on its own after [AUTO_DISMISS_MS]; yellow and red wait for a tap. An [ScanFlowResult.Unpaired]
 * answer needs nothing here: the pairing is cleared and navigation moves to the Pair screen.
 */
class ScanViewModel(
    private val scan: suspend (String) -> ScanFlowResult,
    sources: ScanSources,
    private val presenter: ResultPresenter,
    private val time: DisplayTime,
    private val feedback: ResultFeedback,
    private val nowMillis: () -> Long,
) : ViewModel() {
    private val local = MutableStateFlow(LocalState())
    private var autoDismiss: Job? = null

    private val header: Flow<ScanHeaderUi> = combine(
        sources.isOnline,
        sources.queuedScanCount,
        sources.lastDoorListSync,
        sources.pairingState,
        sources.doorListPretendTime,
    ) { isOnline, queued, lastSync, pairing, pretendTime ->
        val paired = pairing as? PairingState.Paired
        ScanHeaderUi(
            isOnline = isOnline,
            queuedScanCount = queued,
            listUpdatedAt = lastSync?.let(time::clock),
            deviceName = paired?.deviceName,
            venueName = paired?.venueName,
            testClock = pretendTime?.let(DisplayTime::testClock),
        )
    }

    val state: StateFlow<ScanUiState> = combine(header, local) { header, local ->
        ScanUiState(
            header = header,
            result = local.verdict?.let { presenter.present(it, header.queuedScanCount) },
            isChecking = local.gate.isBusy && local.verdict == null,
            hasFlash = local.hasFlash,
            isTorchOn = local.isTorchOn,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ScanUiState())

    fun onQr(text: String) {
        val current = local.value
        if (!current.gate.accepts(text, nowMillis())) return
        local.value = current.copy(gate = current.gate.started(), currentText = text)
        viewModelScope.launch {
            when (val outcome = runScan(text)) {
                is ScanFlowResult.Verdict -> show(outcome.verdict)
                ScanFlowResult.Unpaired -> local.update { it.copy(gate = ScanGate(), currentText = null, verdict = null) }
            }
        }
    }

    fun dismiss() {
        autoDismiss?.cancel()
        local.update { current ->
            val text = current.currentText ?: return@update current
            current.copy(gate = current.gate.dismissed(text, nowMillis()), currentText = null, verdict = null)
        }
    }

    fun onCameraHasFlash(hasFlash: Boolean) {
        local.update { it.copy(hasFlash = hasFlash, isTorchOn = it.isTorchOn && hasFlash) }
    }

    fun toggleTorch() {
        local.update { if (it.hasFlash) it.copy(isTorchOn = !it.isTorchOn) else it }
    }

    override fun onCleared() {
        feedback.release()
    }

    private fun show(verdict: ScanVerdict) {
        local.update { it.copy(verdict = verdict) }
        feedback.play(verdict.colour)
        if (verdict.colour == VerdictColour.GREEN) {
            autoDismiss = viewModelScope.launch {
                delay(AUTO_DISMISS_MS)
                dismiss()
            }
        }
    }

    /** The scan layer stores every scan; if the phone's own database fails, send the patron to the box office. */
    private suspend fun runScan(text: String): ScanFlowResult = try {
        scan(text)
    } catch (e: SQLException) {
        Log.e(LOG_TAG, "Scan could not be stored", e)
        ScanFlowResult.Verdict(
            ScanVerdict(
                kind = VerdictKind.SEE_BOX_OFFICE,
                headline = ScanVerdict.headlineFor(VerdictKind.SEE_BOX_OFFICE),
                message = ScanStrings.MESSAGE_SEE_BOX_OFFICE,
            ),
        )
    }

    companion object {
        /** A green result clears itself after this long; yellow and red stay until tapped. */
        const val AUTO_DISMISS_MS = 3_000L

        private const val STOP_TIMEOUT_MS = 5_000L
        private const val LOG_TAG = "StagemgrScan"
    }
}
