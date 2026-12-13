package org.theaterwit.stagemgrscan.api

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.theaterwit.stagemgrscan.api.MockServerFixture.MOUNT
import org.theaterwit.stagemgrscan.api.MockServerFixture.respond
import java.time.OffsetDateTime

/** Contract: how each status and body maps to an [ApiResult]. */
class ScannerApiResponseTest {
    private val server = MockWebServer()
    private val scannedAt = OffsetDateTime.parse(DocExamples.SCANNED_AT)

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun api(scope: TestScope) = MockServerFixture.api(scope, server.url(MOUNT).toString())

    @Test
    fun `201 pairing answer is Success with the device token and device`() = runTest {
        respond(server, 201, DocExamples.PAIRING_CREATED)

        val result = api(this).pair(server.url(MOUNT).toString(), DocExamples.PAIRING_TOKEN)

        val value = (result as ApiResult.Success).value
        assertEquals(DocExamples.DEVICE_TOKEN, value.deviceToken)
        assertEquals(DeviceInfo(7, "Lobby phone 1"), value.device)
        assertEquals("2026-12-12T18:02:11-06:00", value.serverTime)
    }

    @Test
    fun `422 pairing failed is ServerRejected with the envelope`() = runTest {
        respond(server, 422, DocExamples.PAIRING_FAILED)

        val result = api(this).pair(server.url(MOUNT).toString(), DocExamples.PAIRING_TOKEN)

        assertEquals(
            ApiResult.ServerRejected(422, "pairing_failed", "This pairing code is not valid. Ask an administrator for a new one."),
            result,
        )
    }

    @Test
    fun `200 status answer is Success with the device and api version`() = runTest {
        respond(server, 200, DocExamples.STATUS)

        val value = (api(this).status() as ApiResult.Success).value

        assertEquals(DeviceInfo(7, "Lobby phone 1"), value.device)
        assertEquals(1, value.apiVersion)
        assertEquals("2026-12-12T18:02:40-06:00", value.serverTime)
    }

    @Test
    fun `200 scan answers decode each doc example, not_valid included`() = runTest {
        val api = api(this)
        val cases = mapOf(
            DocExamples.ADMITTED_RESERVED to ScanResults.ADMITTED,
            DocExamples.WRONG_PERFORMANCE_GENERAL to ScanResults.WRONG_PERFORMANCE,
            DocExamples.ALREADY_ADMITTED to ScanResults.ALREADY_ADMITTED,
            DocExamples.NOT_VALID to ScanResults.NOT_VALID,
        )
        for ((body, expected) in cases) {
            respond(server, 200, body)
            val outcome = (api.scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, scannedAt) as ApiResult.Success).value
            assertEquals(expected, outcome.result)
        }
    }

    @Test
    fun `200 general admission answer keeps the ticket count`() = runTest {
        respond(server, 200, DocExamples.WRONG_PERFORMANCE_GENERAL)

        val outcome = (api(this).scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, scannedAt) as ApiResult.Success).value

        assertEquals(2, outcome.ticketCount)
        assertEquals(Seating.GENERAL, outcome.seating)
        assertEquals(4822L, outcome.orderId)
    }

    @Test
    fun `401 is Unauthorized with the server's message`() = runTest {
        respond(server, 401, DocExamples.UNAUTHORIZED)

        val result = api(this).status()

        assertEquals(ApiResult.Unauthorized("This scanner is not paired or has been revoked."), result)
    }

    @Test
    fun `401 on a scan is Unauthorized too`() = runTest {
        respond(server, 401, DocExamples.UNAUTHORIZED)

        val result = api(this).scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, scannedAt)

        assertTrue(result is ApiResult.Unauthorized)
    }

    @Test
    fun `422 invalid on a scan is ServerRejected with the envelope`() = runTest {
        respond(server, 422, DocExamples.INVALID)

        val result = api(this).scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, scannedAt)

        assertEquals(ApiResult.ServerRejected(422, "invalid", "ticket_token is missing."), result)
    }

    @Test
    fun `429 is RateLimited with the server's message`() = runTest {
        respond(server, 429, DocExamples.RATE_LIMITED)

        val result = api(this).scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, scannedAt)

        assertEquals(ApiResult.RateLimited("Too many requests. Wait a moment and try again."), result)
    }

    @Test
    fun `500 with the envelope is ServerRejected with server_error`() = runTest {
        respond(server, 500, """{ "error": "server_error", "message": "Something went wrong." }""")

        val result = api(this).status()

        assertEquals(ApiResult.ServerRejected(500, "server_error", "Something went wrong."), result)
    }

    @Test
    fun `500 with a proxy's HTML page is ServerRejected with only the status`() = runTest {
        respond(server, 502, "<html><body>Bad Gateway</body></html>", contentType = "text/html")

        val result = api(this).status()

        assertEquals(ApiResult.ServerRejected(502, null, null), result)
    }

    @Test
    fun `413 batch too large is ServerRejected with the envelope`() = runTest {
        respond(server, 413, """{ "error": "batch_too_large", "message": "Too many scans in one upload." }""")

        val result = api(this).uploadBatch(listOf(ScanRequest(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, DocExamples.SCANNED_AT)))

        assertEquals(ApiResult.ServerRejected(413, "batch_too_large", "Too many scans in one upload."), result)
    }

    @Test
    fun `a 200 body that is not the expected shape is Malformed`() = runTest {
        val api = api(this)
        respond(server, 200, "<html>Welcome</html>", contentType = "text/html")
        assertTrue(api.status() is ApiResult.Malformed)
        respond(server, 200, """{ "message": "no result field" }""")
        assertTrue(api.scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, scannedAt) is ApiResult.Malformed)
        respond(server, 200, "")
        assertTrue(api.doorList() is ApiResult.Malformed)
    }

    @Test
    fun `a server that has gone away is Unreachable`() = runTest {
        val base = server.url(MOUNT).toString()
        server.close()

        val api = MockServerFixture.api(this, base)

        assertTrue(api.status() is ApiResult.Unreachable)
        assertTrue(api.scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, scannedAt) is ApiResult.Unreachable)
        assertTrue(api.pair(base, DocExamples.PAIRING_TOKEN) is ApiResult.Unreachable)
    }

    @Test
    fun `with no stored pairing an authorized call is Unauthorized and nothing is sent`() = runTest {
        val unpaired = MockServerFixture.api(this, server.url(MOUNT).toString(), deviceToken = null)
        val noServer = MockServerFixture.api(this, baseUrl = null)

        assertEquals(ApiResult.Unauthorized(null), unpaired.status())
        assertEquals(ApiResult.Unauthorized(null), unpaired.doorList())
        assertEquals(ApiResult.Unauthorized(null), noServer.scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, scannedAt))
        assertEquals(0, server.requestCount)
    }
}
