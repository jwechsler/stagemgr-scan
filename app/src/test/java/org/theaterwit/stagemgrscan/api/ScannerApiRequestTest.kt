package org.theaterwit.stagemgrscan.api

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.theaterwit.stagemgrscan.api.MockServerFixture.MOUNT
import org.theaterwit.stagemgrscan.api.MockServerFixture.bodyJson
import org.theaterwit.stagemgrscan.api.MockServerFixture.json
import org.theaterwit.stagemgrscan.api.MockServerFixture.respond
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** Contract: method, path, headers and JSON field names of each scanner API request. */
class ScannerApiRequestTest {
    private val server = MockWebServer()
    private val scannedAt = OffsetDateTime.parse(DocExamples.SCANNED_AT)

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun base(trailingSlash: Boolean) = server.url(MOUNT).toString().trimEnd('/') + if (trailingSlash) "/" else ""

    private fun api(scope: TestScope, trailingSlash: Boolean = false) = MockServerFixture.api(scope, base(trailingSlash))

    private fun assertJsonContentType(contentType: String?) {
        assertTrue("Content-Type was $contentType", contentType!!.startsWith("application/json"))
    }

    @Test
    fun `pair posts the pairing token to pairing under the mount path without a bearer token`() = runTest {
        respond(server, 201, DocExamples.PAIRING_CREATED)

        MockServerFixture.api(this, baseUrl = null, deviceToken = null).pair(base(false), DocExamples.PAIRING_TOKEN)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("$MOUNT/pairing", recorded.url.encodedPath)
        assertNull(recorded.headers["Authorization"])
        assertJsonContentType(recorded.headers["Content-Type"])
        assertEquals(json(DocExamples.PAIRING_REQUEST), bodyJson(recorded))
    }

    @Test
    fun `pair sends no bearer token even when the phone is already paired`() = runTest {
        respond(server, 201, DocExamples.PAIRING_CREATED)

        api(this).pair(base(true), DocExamples.PAIRING_TOKEN)

        val recorded = server.takeRequest()
        assertEquals("$MOUNT/pairing", recorded.url.encodedPath)
        assertNull(recorded.headers["Authorization"])
    }

    @Test
    fun `status is a GET with the bearer token and no body`() = runTest {
        respond(server, 200, DocExamples.STATUS)

        api(this).status()

        val recorded = server.takeRequest()
        assertEquals("GET", recorded.method)
        assertEquals("$MOUNT/status", recorded.url.encodedPath)
        assertEquals("Bearer ${DocExamples.DEVICE_TOKEN}", recorded.headers["Authorization"])
        assertTrue((recorded.body?.size ?: 0) == 0)
    }

    @Test
    fun `scan posts ticket_token, client_scan_id and scanned_at with the bearer token`() = runTest {
        respond(server, 200, DocExamples.ADMITTED_RESERVED)

        api(this).scan(DocExamples.TICKET_URL, DocExamples.CLIENT_SCAN_ID, scannedAt)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("$MOUNT/scans", recorded.url.encodedPath)
        assertEquals("Bearer ${DocExamples.DEVICE_TOKEN}", recorded.headers["Authorization"])
        assertJsonContentType(recorded.headers["Content-Type"])
        assertEquals(json(DocExamples.SCAN_REQUEST), bodyJson(recorded))
    }

    @Test
    fun `scan sends a UTC scanned_at with a Z offset, never a bare local time`() = runTest {
        respond(server, 200, DocExamples.ADMITTED_RESERVED)

        api(this).scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, OffsetDateTime.of(2026, 12, 13, 1, 12, 0, 0, ZoneOffset.UTC))

        val sent = bodyJson(server.takeRequest()).jsonObject["scanned_at"]!!.jsonPrimitive.content
        assertEquals("2026-12-13T01:12:00Z", sent)
    }

    @Test
    fun `batch posts every item with all three fields to scans batch`() = runTest {
        respond(server, 200, DocExamples.BATCH_RESPONSE)
        val items = listOf(
            ScanRequest(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, DocExamples.SCANNED_AT),
            ScanRequest(DocExamples.OTHER_TICKET_TOKEN, DocExamples.OTHER_CLIENT_SCAN_ID, "2026-12-12T19:13:40-06:00"),
        )

        api(this).uploadBatch(items)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("$MOUNT/scans/batch", recorded.url.encodedPath)
        assertEquals("Bearer ${DocExamples.DEVICE_TOKEN}", recorded.headers["Authorization"])
        assertJsonContentType(recorded.headers["Content-Type"])
        // The doc's request example, with the scanned_at the doc says each item needs.
        val expected = DocExamples.BATCH_REQUEST.replace(
            "\"client_scan_id\": \"9b0e7d55-3c1a-4f7e-8d26-1a2b3c4d5e6f\"",
            "\"client_scan_id\": \"9b0e7d55-3c1a-4f7e-8d26-1a2b3c4d5e6f\", \"scanned_at\": \"2026-12-12T19:13:40-06:00\"",
        )
        assertEquals(json(expected), bodyJson(recorded))
    }

    @Test
    fun `door list is a GET with the bearer token`() = runTest {
        respond(server, 200, DocExamples.DOOR_LIST)

        api(this).doorList()

        val recorded = server.takeRequest()
        assertEquals("GET", recorded.method)
        assertEquals("$MOUNT/door_list", recorded.url.encodedPath)
        assertEquals("Bearer ${DocExamples.DEVICE_TOKEN}", recorded.headers["Authorization"])
    }

    @Test
    fun `every endpoint keeps the mount path whether or not the base URL ends in a slash`() = runTest {
        for (trailingSlash in listOf(false, true)) {
            val api = api(this, trailingSlash)
            respond(server, 201, DocExamples.PAIRING_CREATED)
            api.pair(base(trailingSlash), DocExamples.PAIRING_TOKEN)
            respond(server, 200, DocExamples.STATUS)
            api.status()
            respond(server, 200, DocExamples.ADMITTED_RESERVED)
            api.scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, scannedAt)
            respond(server, 200, DocExamples.BATCH_RESPONSE)
            api.uploadBatch(listOf(ScanRequest(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, DocExamples.SCANNED_AT)))
            respond(server, 200, DocExamples.DOOR_LIST)
            api.doorList()

            val paths = List(5) { server.takeRequest().url.encodedPath }
            assertEquals(
                "trailing slash = $trailingSlash",
                listOf("pairing", "status", "scans", "scans/batch", "door_list").map { "$MOUNT/$it" },
                paths,
            )
        }
    }

    @Test
    fun `a request body has only the contract's field names`() = runTest {
        respond(server, 200, DocExamples.ADMITTED_RESERVED)

        api(this).scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, scannedAt)

        val body = bodyJson(server.takeRequest()) as JsonObject
        assertEquals(setOf("ticket_token", "client_scan_id", "scanned_at"), body.keys)
    }
}
