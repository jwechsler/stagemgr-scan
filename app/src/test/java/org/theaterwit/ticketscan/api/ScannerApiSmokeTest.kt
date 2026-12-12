package org.theaterwit.ticketscan.api

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.OffsetDateTime

class ScannerApiSmokeTest {
    private val server = MockWebServer()

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun api(dispatcherScope: kotlinx.coroutines.test.TestScope) = ScannerApi(
        baseUrl = { server.url("/tickets/api/scanner/v1/").toString() },
        deviceToken = { "EXAMPLE-device-token" },
        dispatcher = StandardTestDispatcher(dispatcherScope.testScheduler),
        client = OkHttpClient(),
    )

    @Test
    fun `scan posts under the mount path with the bearer token and reads the outcome`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body("""{"result":"admitted","message":"Admitted","order_id":4821,"brand_new_field":true}""")
                .build(),
        )

        val result = api(this).scan(
            "EXAMPLEticketTOKENnotREAL0000000",
            "4f1c2a9e",
            OffsetDateTime.parse("2026-12-12T19:12:05-06:00"),
        )

        assertEquals(ScanResults.ADMITTED, (result as ApiResult.Success).value.result)
        val recorded = server.takeRequest()
        assertEquals("/tickets/api/scanner/v1/scans", recorded.url.encodedPath)
        assertEquals("Bearer EXAMPLE-device-token", recorded.headers["Authorization"])
    }

    @Test
    fun `401 is Unauthorized with the server's message`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(401)
                .body("""{"error":"unauthorized","message":"This scanner is not paired or has been revoked."}""")
                .build(),
        )

        val result = api(this).status()

        assertTrue(result is ApiResult.Unauthorized)
        assertEquals("This scanner is not paired or has been revoked.", (result as ApiResult.Unauthorized).message)
    }
}
