package org.theaterwit.stagemgrscan.pairing

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM with a key generated inside the Android Keystore: the key never leaves the
 * Keystore, so a copy of the app's files cannot be decrypted elsewhere. Stored form is
 * Base64 of IV followed by ciphertext.
 */
class KeystoreTokenCipher(private val keyAlias: String = DEFAULT_ALIAS) : TokenCipher {
    override fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val sealed = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(iv + sealed)
    }

    override fun decrypt(cipherText: String): String {
        try {
            val bytes = Base64.getDecoder().decode(cipherText)
            if (bytes.size <= IV_BYTES) throw TokenCipherException("Stored token is too short")
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val existing = existingKey() ?: throw TokenCipherException("Keystore key is missing")
            cipher.init(Cipher.DECRYPT_MODE, existing, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            return String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            throw TokenCipherException("Stored token could not be decrypted", e)
        } catch (e: IllegalArgumentException) {
            throw TokenCipherException("Stored token is not Base64", e)
        }
    }

    private fun key(): SecretKey = existingKey() ?: generateKey()

    private fun existingKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun generateKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            .apply { init(spec) }
            .generateKey()
    }

    private companion object {
        const val DEFAULT_ALIAS = "stagemgrscan_device_token"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128

        /** The Keystore generates a 12-byte IV for GCM. */
        const val IV_BYTES = 12
    }
}
