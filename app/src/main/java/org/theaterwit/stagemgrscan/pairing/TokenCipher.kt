package org.theaterwit.stagemgrscan.pairing

/**
 * Encrypts the device token before it is stored. The Android one keeps its key in the
 * Keystore ([KeystoreTokenCipher]); tests use a fake.
 */
interface TokenCipher {
    /** Ciphertext as printable text, safe to store in preferences. */
    fun encrypt(plainText: String): String

    /** @throws TokenCipherException when [cipherText] cannot be decrypted (key gone, data damaged). */
    fun decrypt(cipherText: String): String
}

/** Decryption failed. Never carries the plain or cipher text. */
class TokenCipherException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The handful of key/value operations the pairing store needs; SharedPreferences on Android. */
interface KeyValueStorage {
    fun getString(key: String): String?

    fun getLong(key: String): Long?

    /** Writes every entry at once; a null value removes the key. */
    fun putAll(values: Map<String, Any?>)

    fun clear()
}
