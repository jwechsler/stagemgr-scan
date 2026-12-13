package org.theaterwit.stagemgrscan.ui.recent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.theaterwit.stagemgrscan.scan.OutcomeMapper
import org.theaterwit.stagemgrscan.scan.ScanVerdict
import org.theaterwit.stagemgrscan.scan.VerdictColour
import org.theaterwit.stagemgrscan.store.ScanRecord
import org.theaterwit.stagemgrscan.store.UploadState
import org.theaterwit.stagemgrscan.ui.common.DisplayTime

/** Where a scan stands with the server, in the usher's terms. */
sealed interface UploadLabel {
    data object Waiting : UploadLabel

    data object Uploaded : UploadLabel

    /** The server's answer for an offline scan differs from what the phone showed. [serverHeadline] e.g. "Already admitted". */
    data class Disagreed(val serverHeadline: String) : UploadLabel

    data class Refused(val reason: String?) : UploadLabel
}

data class RecentRowUi(
    val id: String,
    val time: String,
    val colour: VerdictColour,
    val headline: String,
    val holderName: String?,
    val seatsLine: String?,
    /** Null for a scan the server answered live: nothing to upload, nothing to say. */
    val upload: UploadLabel?,
)

data class RecentUiState(val rows: List<RecentRowUi> = emptyList(), val isLoading: Boolean = true)

class RecentViewModel(recentScans: Flow<List<ScanRecord>>, private val time: DisplayTime) : ViewModel() {
    val state: StateFlow<RecentUiState> = recentScans
        .map { records -> RecentUiState(rows = records.map(::row), isLoading = false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RecentUiState())

    private fun row(record: ScanRecord) = RecentRowUi(
        id = record.clientScanId,
        time = time.clock(record.scannedAt),
        colour = record.verdictKind.colour,
        headline = record.headline,
        holderName = record.holderName,
        seatsLine = record.seatsLine,
        upload = uploadLabel(record),
    )

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun uploadLabel(record: ScanRecord): UploadLabel? = when (record.uploadState) {
            UploadState.NOT_NEEDED -> null
            UploadState.QUEUED -> UploadLabel.Waiting
            UploadState.REFUSED -> UploadLabel.Refused(record.serverMessage?.takeIf { it.isNotBlank() })
            UploadState.UPLOADED -> {
                val result = record.serverResult
                if (record.isConflict && result != null) {
                    UploadLabel.Disagreed(ScanVerdict.headlineFor(OutcomeMapper.kindFor(result)))
                } else {
                    UploadLabel.Uploaded
                }
            }
        }
    }
}
