package org.theaterwit.stagemgrscan.pairing

import kotlinx.coroutines.flow.StateFlow

/** Whether this phone is paired, as the screens show it. Never carries the device token. */
sealed interface PairingState {
    /** [venueName] is the venue this device is assigned to in Stagemgr; null when it covers all venues. */
    data class Paired(val deviceName: String, val server: String, val venueName: String? = null) : PairingState

    data object NotPaired : PairingState
}

/**
 * A saved pairing: the API base URL from the pairing QR and what `POST /pairing` returned.
 * Holds the device token, so toString hides it.
 *
 * @property venueName the venue an administrator assigned this device to, as the server last
 *   reported it; null when the device covers all venues. Display only: the server decides
 *   which tickets this device admits.
 */
data class StoredPairing(
    val serverBaseUrl: String,
    val deviceToken: String,
    val deviceId: Long,
    val deviceName: String,
    val venueName: String? = null,
) {
    override fun toString(): String =
        "StoredPairing(serverBaseUrl=$serverBaseUrl, deviceToken=<hidden>, deviceId=$deviceId, " +
            "deviceName=$deviceName, venueName=$venueName)"
}

/** The device's venue as the server names it on the wire. */
object DeviceVenue {
    /** A missing, null or blank wire value all mean the device covers all venues. */
    fun fromWire(venue: String?): String? = venue?.trim()?.takeIf { it.isNotEmpty() }
}

/** Where the pairing lives. The device token is never written anywhere in clear text. */
interface PairingStore {
    val state: StateFlow<PairingState>

    /** The saved pairing, or null when not paired. Synchronous: the API client reads it per request. */
    fun current(): StoredPairing?

    fun save(pairing: StoredPairing)

    /**
     * Records the venue the server now reports for this device ([venueName] null: all venues).
     * An administrator can reassign a paired device at any time, so this is called with every
     * answer that names the venue. Does nothing when not paired.
     */
    fun updateVenue(venueName: String?)

    /** Forgets the pairing (unpair, or the server said the token is dead). */
    fun clear()
}
