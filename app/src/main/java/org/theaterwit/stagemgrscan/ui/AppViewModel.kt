package org.theaterwit.stagemgrscan.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.theaterwit.stagemgrscan.pairing.PairingState

/** Holds which screen shows; the rules are [Navigator]'s. */
class AppViewModel(pairingState: StateFlow<PairingState>) : ViewModel() {
    private val mutableNav = MutableStateFlow(Navigator.initial(pairingState.value))
    val nav: StateFlow<NavState> = mutableNav.asStateFlow()

    init {
        viewModelScope.launch {
            pairingState.collect { pairing -> mutableNav.update { Navigator.onPairingChanged(it, pairing) } }
        }
    }

    fun open(destination: Destination) {
        mutableNav.update { Navigator.open(it, destination) }
    }

    /** The usher tapped Start scanning on the Paired confirmation. */
    fun startScanning() {
        mutableNav.update { Navigator.startScanning(it) }
    }

    /** True when Back was handled here; false lets Android close the app as usual. */
    fun back(): Boolean {
        val previous = Navigator.back(mutableNav.value) ?: return false
        mutableNav.value = previous
        return true
    }
}
