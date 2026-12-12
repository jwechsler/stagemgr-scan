package org.theaterwit.ticketscan.ui

import org.theaterwit.ticketscan.pairing.PairingState

enum class Destination { PAIR, SCAN, RECENT, SETTINGS }

/**
 * Which screen shows. [showUnpairedNotice] is set when the phone stopped being paired without
 * the usher choosing it (the server refused this phone), so the Pair screen says why.
 */
data class NavState(val destination: Destination, val showUnpairedNotice: Boolean = false)

/**
 * The app's navigation rules, as pure functions over [NavState]. Pairing decides the rest:
 * an unpaired phone only ever shows [Destination.PAIR], and pairing goes straight to scanning.
 */
object Navigator {
    fun initial(pairing: PairingState): NavState =
        NavState(if (pairing is PairingState.Paired) Destination.SCAN else Destination.PAIR)

    fun onPairingChanged(current: NavState, pairing: PairingState): NavState = when {
        pairing is PairingState.Paired && current.destination == Destination.PAIR -> NavState(Destination.SCAN)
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

    /** Android's Back: from Recent scans or Settings to Scan; null means leave the app as usual. */
    fun back(current: NavState): NavState? = when (current.destination) {
        Destination.RECENT, Destination.SETTINGS -> NavState(Destination.SCAN)
        Destination.SCAN, Destination.PAIR -> null
    }
}
