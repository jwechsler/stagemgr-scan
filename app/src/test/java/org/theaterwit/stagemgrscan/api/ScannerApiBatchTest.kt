package org.theaterwit.stagemgrscan.api

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.theaterwit.stagemgrscan.api.MockServerFixture.MOUNT
import org.theaterwit.stagemgrscan.api.MockServerFixture.respond

/** Contract: `POST /scans/batch` answers one result per item, in order, outcome or refusal. */
class ScannerApiBatchTest {
    private val server = MockWebServer()
    private val items = listOf(
        ScanRequest(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, DocExamples.SCANNED_AT),
        ScanRequest(DocExamples.OTHER_TICKET_TOKEN, DocExamples.OTHER_CLIENT_SCAN_ID, DocExamples.SCANNED_AT),
    )

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun api(scope: TestScope) = MockServerFixture.api(scope, server.url(MOUNT).toString())

    @Test
    fun `the doc's batch answer is one outcome and one refused item, in order`() = runTest {
        respond(server, 200, DocExamples.BATCH_RESPONSE)

        val results = (api(this).uploadBatch(items) as ApiResult.Success).value

        assertEquals(2, results.size)
        val first = results[0] as BatchItemResult.Outcome
        assertEquals(DocExamples.CLIENT_SCAN_ID, first.clientScanId)
        assertEquals(ScanResults.ADMITTED, first.outcome.result)
        assertEquals(4821L, first.outcome.orderId)
        assertEquals(listOf("C-4", "C-5"), first.outcome.seats)
        assertEquals(
            BatchItemResult.Refused(DocExamples.OTHER_CLIENT_SCAN_ID, "invalid", "scanned_at is missing."),
            results[1],
        )
    }

    @Test
    fun `an item with a null error is an outcome`() = runTest {
        respond(
            server,
            200,
            """{"results":[{"client_scan_id":"${DocExamples.CLIENT_SCAN_ID}","error":null,"result":"already_admitted"}]}""",
        )

        val results = (api(this).uploadBatch(items.take(1)) as ApiResult.Success).value

        assertEquals(ScanResults.ALREADY_ADMITTED, (results.single() as BatchItemResult.Outcome).outcome.result)
    }

    @Test
    fun `a batch answer item without a client_scan_id is Malformed`() = runTest {
        respond(server, 200, """{"results":[{"result":"admitted"}]}""")

        assertTrue(api(this).uploadBatch(items.take(1)) is ApiResult.Malformed)
    }

    @Test
    fun `an empty queue sends nothing`() = runTest {
        assertEquals(ApiResult.Success(emptyList<BatchItemResult>()), api(this).uploadBatch(emptyList()))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `500 items is one request and more than 500 is refused before sending`() = runTest {
        val api = api(this)
        val item = items.first()
        respond(server, 200, """{"results":[]}""")
        assertTrue(api.uploadBatch(List(ScannerApi.MAX_BATCH_SIZE) { item }) is ApiResult.Success)
        assertEquals(1, server.requestCount)

        try {
            api.uploadBatch(List(ScannerApi.MAX_BATCH_SIZE + 1) { item })
            fail("A batch over the server's limit must not be sent")
        } catch (e: IllegalArgumentException) {
            assertTrue(!e.message.orEmpty().contains(DocExamples.TICKET_TOKEN))
        }
        assertEquals(1, server.requestCount)
    }
}
