package org.theaterwit.stagemgrscan.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.theaterwit.stagemgrscan.api.DocExamples

/** Contract: the pairing QR is JSON `{ "v": 1, "server": <API base URL>, "pairing_token": … }`. */
class PairingCodeParseTest {
    private fun problemOf(text: String): PairingCode.Problem? =
        (PairingCode.parse(text) as? PairingCode.Result.Invalid)?.problem

    @Test
    fun `reads the server and pairing token from the doc's example payload`() {
        val result = PairingCode.parse(DocExamples.PAIRING_QR)
        val code = (result as PairingCode.Result.Valid).code
        assertEquals(DocExamples.SERVER, code.server)
        assertEquals(DocExamples.PAIRING_TOKEN, code.pairingToken)
    }

    @Test
    fun `accepts an http server for a local install`() {
        val text = """{"v":1,"server":"http://192.168.1.20:8080/tickets/api/scanner/v1","pairing_token":"abc"}"""
        assertEquals("http://192.168.1.20:8080/tickets/api/scanner/v1", (PairingCode.parse(text) as PairingCode.Result.Valid).code.server)
    }

    @Test
    fun `ignores fields a newer server adds to a version 1 payload`() {
        val text = """{"v":1,"server":"${DocExamples.SERVER}","pairing_token":"abc","device_name":"Lobby phone 1"}"""
        assertEquals(true, PairingCode.parse(text) is PairingCode.Result.Valid)
    }

    @Test
    fun `refuses a payload version other than 1`() {
        assertEquals(PairingCode.Problem.UNSUPPORTED_VERSION, problemOf(DocExamples.PAIRING_QR.replace("\"v\": 1", "\"v\": 2")))
        assertEquals(PairingCode.Problem.UNSUPPORTED_VERSION, problemOf(DocExamples.PAIRING_QR.replace("\"v\": 1", "\"v\": 0")))
    }

    @Test
    fun `refuses a payload with no version`() {
        val text = """{"server":"${DocExamples.SERVER}","pairing_token":"abc"}"""
        assertEquals(PairingCode.Problem.UNSUPPORTED_VERSION, problemOf(text))
    }

    @Test
    fun `refuses a payload missing the server or the pairing token`() {
        assertEquals(PairingCode.Problem.MISSING_FIELD, problemOf("""{"v":1,"pairing_token":"abc"}"""))
        assertEquals(PairingCode.Problem.MISSING_FIELD, problemOf("""{"v":1,"server":"${DocExamples.SERVER}"}"""))
        assertEquals(PairingCode.Problem.MISSING_FIELD, problemOf("""{"v":1,"server":"  ","pairing_token":"abc"}"""))
        assertEquals(PairingCode.Problem.MISSING_FIELD, problemOf("""{"v":1,"server":"${DocExamples.SERVER}","pairing_token":""}"""))
    }

    @Test
    fun `refuses a server that is not an http or https URL`() {
        assertEquals(PairingCode.Problem.BAD_SERVER, problemOf("""{"v":1,"server":"ftp://tickets.example.org/x","pairing_token":"abc"}"""))
        assertEquals(PairingCode.Problem.BAD_SERVER, problemOf("""{"v":1,"server":"javascript:alert(1)","pairing_token":"abc"}"""))
        assertEquals(PairingCode.Problem.BAD_SERVER, problemOf("""{"v":1,"server":"tickets.example.org","pairing_token":"abc"}"""))
    }

    @Test
    fun `text that is not a JSON object is not a pairing code`() {
        assertEquals(PairingCode.Problem.NOT_PAIRING_CODE, problemOf("hello"))
        assertEquals(PairingCode.Problem.NOT_PAIRING_CODE, problemOf(DocExamples.TICKET_URL))
        assertEquals(PairingCode.Problem.NOT_PAIRING_CODE, problemOf("[1,2,3]"))
        assertEquals(PairingCode.Problem.NOT_PAIRING_CODE, problemOf("{\"v\":1,"))
        assertEquals(PairingCode.Problem.NOT_PAIRING_CODE, problemOf(""))
    }

    @Test
    fun `fields of the wrong type are not a pairing code`() {
        assertEquals(PairingCode.Problem.NOT_PAIRING_CODE, problemOf("""{"v":"one","server":"${DocExamples.SERVER}","pairing_token":"abc"}"""))
    }

    @Test
    fun `toString never shows the pairing token`() {
        val result = PairingCode.parse(DocExamples.PAIRING_QR)
        assertFalse(result.toString().contains(DocExamples.PAIRING_TOKEN))
        assertFalse((result as PairingCode.Result.Valid).code.toString().contains(DocExamples.PAIRING_TOKEN))
    }
}
