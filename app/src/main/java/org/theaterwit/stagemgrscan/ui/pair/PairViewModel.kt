package org.theaterwit.stagemgrscan.ui.pair

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.theaterwit.stagemgrscan.pairing.PairingResult

/** What the Pair screen shows under its instruction. */
sealed interface PairUiState {
    /** Camera on, looking for the pairing QR. */
    data object Scanning : PairUiState

    /** A code was read; waiting for the server. */
    data object Pairing : PairUiState

    /** [message] is written for an usher; "Try again" returns to [Scanning]. */
    data class Failed(val message: String) : PairUiState
}

/**
 * Pairs from the first QR the camera reads, ignoring further frames until the attempt ends.
 * On success the pairing store changes and navigation moves to the Paired confirmation; this screen
 * goes back to [PairUiState.Scanning] so it is ready if the phone is ever unpaired again.
 */
class PairViewModel(private val pair: suspend (String) -> PairingResult) : ViewModel() {
    private val mutableState = MutableStateFlow<PairUiState>(PairUiState.Scanning)
    val state: StateFlow<PairUiState> = mutableState.asStateFlow()

    fun onQr(text: String) {
        if (mutableState.value != PairUiState.Scanning) return
        mutableState.value = PairUiState.Pairing
        viewModelScope.launch {
            mutableState.value = when (val result = pair(text)) {
                is PairingResult.Paired -> PairUiState.Scanning
                is PairingResult.Failed -> PairUiState.Failed(result.message)
            }
        }
    }

    fun tryAgain() {
        if (mutableState.value is PairUiState.Failed) mutableState.value = PairUiState.Scanning
    }
}
