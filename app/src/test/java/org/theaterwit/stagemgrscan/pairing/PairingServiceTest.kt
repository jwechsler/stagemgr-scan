package org.theaterwit.stagemgrscan.pairing

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.theaterwit.stagemgrscan.api.ApiResult
import org.theaterwit.stagemgrscan.api.DeviceInfo
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.api.PairingResponse
import org.theaterwit.stagemgrscan.fakes.FakeScannerClient
import org.theaterwit.stagemgrscan.fakes.InMemoryPairingStore
import java.io.IOException

class PairingServiceTest {
    private val client = FakeScannerClient()
    private val store = InMemoryPairingStore()
    private val service = PairingService(client, store)

    @Test
    fun `a good pairing code stores the server, device token and device name`() = runTest {
        client.pairAnswer = ApiResult.Success(PairingResponse(DocExamples.DEVICE_TOKEN, DeviceInfo(7, "Lobby phone 1")))

        val result = service.pair(DocExamples.PAIRING_QR)

        assertEquals(PairingResult.Paired("Lobby phone 1", DocExamples.SERVER), result)
        assertEquals(StoredPairing(DocExamples.SERVER, DocExamples.DEVICE_TOKEN, 7, "Lobby phone 1"), store.current())
        assertEquals(PairingState.Paired("Lobby phone 1", DocExamples.SERVER), store.state.value)
        assertFalse("the result never carries the token", result.toString().contains(DocExamples.DEVICE_TOKEN))
    }

    @Test
    fun `invalid QR text never calls the network`() = runTest {
        for (text in listOf("hello", DocExamples.TICKET_URL, """{"v":2,"server":"https://x.example","pairing_token":"a"}""", """{"v":1}""")) {
            val result = service.pair(text) as PairingResult.Failed
            assertEquals(text, PairingResult.Reason.INVALID_QR, result.reason)
        }

        assertEquals(0, client.pairCalls)
        assertNull(store.current())
    }

    @Test
    fun `a 422 from the server surfaces the server's message`() = runTest {
        val message = "This pairing code is not valid. Ask an administrator for a new one."
        client.pairAnswer = ApiResult.ServerRejected(422, "pairing_failed", message)

        val result = service.pair(DocExamples.PAIRING_QR) as PairingResult.Failed

        assertEquals(PairingResult.Reason.SERVER_REFUSED, result.reason)
        assertEquals(message, result.message)
        assertNull(store.current())
    }

    @Test
    fun `an unreachable server gives its own message`() = runTest {
        client.pairAnswer = ApiResult.Unreachable(IOException("no route"))

        val result = service.pair(DocExamples.PAIRING_QR) as PairingResult.Failed

        assertEquals(PairingResult.Reason.UNREACHABLE, result.reason)
        assertEquals(PairingStrings.UNREACHABLE, result.message)
        assertNull(store.current())
    }
}
