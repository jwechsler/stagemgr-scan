package org.theaterwit.stagemgrscan.api

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.serialization.json.JsonElement
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient

/** Shared MockWebServer helpers: the server mounts the API at `/tickets/api/scanner/v1`. */
object MockServerFixture {
    const val MOUNT = "/tickets/api/scanner/v1"

    fun respond(server: MockWebServer, code: Int, body: String, contentType: String = "application/json") {
        server.enqueue(
            MockResponse.Builder()
                .code(code)
                .setHeader("Content-Type", contentType)
                .body(body)
                .build(),
        )
    }

    fun api(
        scope: TestScope,
        baseUrl: String?,
        deviceToken: String? = DocExamples.DEVICE_TOKEN,
    ): ScannerApi = ScannerApi(
        baseUrl = { baseUrl },
        deviceToken = { deviceToken },
        dispatcher = StandardTestDispatcher(scope.testScheduler),
        client = OkHttpClient(),
    )

    fun bodyJson(request: RecordedRequest): JsonElement =
        ApiJson.parseToJsonElement(request.body!!.utf8())

    fun json(text: String): JsonElement = ApiJson.parseToJsonElement(text)
}
