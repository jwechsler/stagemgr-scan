package org.theaterwit.stagemgrscan.pairing

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [PairingStore] over plain key/value storage, with the device token encrypted by [cipher].
 * Plain Kotlin: Android supplies SharedPreferences and the Keystore cipher.
 *
 * A stored token that cannot be decrypted (for example the Keystore key was lost) counts as
 * not paired, and the leftovers are cleared so the usher is sent to pair again.
 */
class EncryptedPairingStore(
    private val storage: KeyValueStorage,
    private val cipher: TokenCipher,
) : PairingStore {
    private val lock = Any()
    private var cached: StoredPairing? = load()
    private val mutableState = MutableStateFlow(stateOf(cached))

    override val state: StateFlow<PairingState> = mutableState.asStateFlow()

    override fun current(): StoredPairing? = synchronized(lock) { cached }

    override fun save(pairing: StoredPairing) {
        synchronized(lock) {
            storage.putAll(
                mapOf(
                    KEY_SERVER to pairing.serverBaseUrl,
                    KEY_TOKEN to cipher.encrypt(pairing.deviceToken),
                    KEY_DEVICE_ID to pairing.deviceId,
                    KEY_DEVICE_NAME to pairing.deviceName,
                    KEY_VENUE_NAME to pairing.venueName,
                ),
            )
            cached = pairing
            mutableState.value = stateOf(pairing)
        }
    }

    override fun updateVenue(venueName: String?) {
        synchronized(lock) {
            val pairing = cached ?: return
            if (pairing.venueName == venueName) return
            // Only this key is written, so the token is not encrypted again; null removes the key.
            storage.putAll(mapOf(KEY_VENUE_NAME to venueName))
            val updated = pairing.copy(venueName = venueName)
            cached = updated
            mutableState.value = stateOf(updated)
        }
    }

    override fun clear() {
        synchronized(lock) {
            storage.clear()
            cached = null
            mutableState.value = PairingState.NotPaired
        }
    }

    private fun load(): StoredPairing? {
        val server = storage.getString(KEY_SERVER)
        val cipherText = storage.getString(KEY_TOKEN)
        val deviceId = storage.getLong(KEY_DEVICE_ID)
        val deviceName = storage.getString(KEY_DEVICE_NAME)
        if (server == null || cipherText == null || deviceId == null || deviceName == null) return null
        val token = try {
            cipher.decrypt(cipherText)
        } catch (_: TokenCipherException) {
            storage.clear()
            return null
        }
        // No venue key: the device covers all venues, or was paired before devices had venues.
        return StoredPairing(server, token, deviceId, deviceName, storage.getString(KEY_VENUE_NAME))
    }

    private companion object {
        const val KEY_SERVER = "server_base_url"
        const val KEY_TOKEN = "device_token_ciphertext"
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_DEVICE_NAME = "device_name"
        const val KEY_VENUE_NAME = "venue_name"

        fun stateOf(pairing: StoredPairing?): PairingState =
            if (pairing == null) PairingState.NotPaired else PairingState.Paired(pairing.deviceName, pairing.serverBaseUrl, pairing.venueName)
    }
}
