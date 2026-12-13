package org.theaterwit.stagemgrscan.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.fakes.FakeTokenCipher
import org.theaterwit.stagemgrscan.fakes.InMemoryKeyValueStorage

class EncryptedPairingStoreTest {
    private val storage = InMemoryKeyValueStorage()
    private val cipher = FakeTokenCipher()
    private val pairing = StoredPairing(DocExamples.SERVER, DocExamples.DEVICE_TOKEN, 7, "Lobby phone 1")

    @Test
    fun `state goes from not paired to paired and back to not paired on clear`() {
        val store = EncryptedPairingStore(storage, cipher)
        assertEquals(PairingState.NotPaired, store.state.value)
        assertNull(store.current())

        store.save(pairing)
        assertEquals(PairingState.Paired("Lobby phone 1", DocExamples.SERVER), store.state.value)
        assertEquals(pairing, store.current())

        store.clear()
        assertEquals(PairingState.NotPaired, store.state.value)
        assertNull(store.current())
        assertTrue(storage.values.isEmpty())
    }

    @Test
    fun `the token is stored only encrypted and round-trips through the cipher`() {
        EncryptedPairingStore(storage, cipher).save(pairing)

        assertEquals(1, cipher.encryptCalls)
        assertFalse(storage.values.values.any { it.toString().contains(DocExamples.DEVICE_TOKEN) })

        val reopened = EncryptedPairingStore(storage, cipher)
        assertEquals(1, cipher.decryptCalls)
        assertEquals(pairing, reopened.current())
        assertEquals(PairingState.Paired("Lobby phone 1", DocExamples.SERVER), reopened.state.value)
    }

    @Test
    fun `a token that cannot be decrypted counts as not paired and the leftovers are cleared`() {
        EncryptedPairingStore(storage, cipher).save(pairing)
        cipher.failDecrypt = true

        val reopened = EncryptedPairingStore(storage, cipher)

        assertNull(reopened.current())
        assertEquals(PairingState.NotPaired, reopened.state.value)
        assertTrue(storage.values.isEmpty())
    }

    @Test
    fun `nothing's toString shows the device token`() {
        val store = EncryptedPairingStore(storage, cipher)
        store.save(pairing)

        val shown = listOf(store.current(), store.state.value, store, pairing, storage.values)
        shown.forEach { assertFalse("$it", it.toString().contains(DocExamples.DEVICE_TOKEN)) }
        assertFalse(TokenCipherException("cannot decrypt").toString().contains(DocExamples.DEVICE_TOKEN))
    }
}
