package org.theaterwit.stagemgrscan.pairing

import kotlinx.coroutines.flow.StateFlow

/** Whether this phone is paired, as the screens show it. Never carries the device token. */
sealed interface PairingState {
    data class Paired(val deviceName: String, val server: String) : PairingState

    data object NotPaired : PairingState
}

/**
 * A saved pairing: the API base URL from the pairing QR and what `POST /pairing` returned.
 * Holds the device token, so toString hides it.
 */
data class StoredPairing(
    val serverBaseUrl: String,
    val deviceToken: String,
    val deviceId: Long,
    val deviceName: String,
) {
    override fun toString(): String =
        "StoredPairing(serverBaseUrl=$serverBaseUrl, deviceToken=<hidden>, deviceId=$deviceId, deviceName=$deviceName)"
}

/** Where the pairing lives. The device token is never written anywhere in clear text. */
interface PairingStore {
    val state: StateFlow<PairingState>

    /** The saved pairing, or null when not paired. Synchronous: the API client reads it per request. */
    fun current(): StoredPairing?

    fun save(pairing: StoredPairing)

    /** Forgets the pairing (unpair, or the server said the token is dead). */
    fun clear()
}
