package org.theaterwit.stagemgrscan.ui

import org.theaterwit.stagemgrscan.pairing.PairingState

/** [PAIRED] is the confirmation shown once, right after this phone is paired in this session. */
enum class Destination { PAIR, PAIRED, SCAN, RECENT, SETTINGS }

/**
 * Which screen shows. [showUnpairedNotice] is set when the phone stopped being paired without
 * the usher choosing it (the server refused this phone), so the Pair screen says why.
 */
data class NavState(val destination: Destination, val showUnpairedNotice: Boolean = false)

/**
 * The app's navigation rules, as pure functions over [NavState]. Pairing decides the rest:
 * an unpaired phone only ever shows [Destination.PAIR]. Pairing from the Pair screen shows
 * [Destination.PAIRED] until the usher taps Start scanning; a phone already paired when the app
 * starts goes straight to [Destination.SCAN].
 */
object Navigator {
    fun initial(pairing: PairingState): NavState =
        NavState(if (pairing is PairingState.Paired) Destination.SCAN else Destination.PAIR)

    fun onPairingChanged(current: NavState, pairing: PairingState): NavState = when {
        pairing is PairingState.Paired && current.destination == Destination.PAIR -> NavState(Destination.PAIRED)
        pairing is PairingState.Paired -> current
        current.destination == Destination.PAIR -> current
        // Unpairing from Settings is the usher's own choice; anywhere else the server ended it.
        else -> NavState(Destination.PAIR, showUnpairedNotice = current.destination != Destination.SETTINGS)
    }

    /** Opens [destination] if allowed: nothing but Pair while unpaired, and Pair never by request. */
    fun open(current: NavState, destination: Destination): NavState = when {
        current.destination == Destination.PAIR || destination == Destination.PAIR -> current
        else -> NavState(destination)
    }

    /** The Paired confirmation's button: on to Scan. Anywhere else it changes nothing. */
    fun startScanning(current: NavState): NavState =
        if (current.destination == Destination.PAIRED) NavState(Destination.SCAN) else current

    /** Android's Back: from Recent scans or Settings to Scan; null means leave the app as usual. */
    fun back(current: NavState): NavState? = when (current.destination) {
        Destination.RECENT, Destination.SETTINGS -> NavState(Destination.SCAN)
        Destination.SCAN, Destination.PAIR, Destination.PAIRED -> null
    }
}
