package org.theaterwit.stagemgrscan.api

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.theaterwit.stagemgrscan.api.MockServerFixture.MOUNT
import org.theaterwit.stagemgrscan.api.MockServerFixture.respond
import org.theaterwit.stagemgrscan.scan.OfflineJudge
import org.theaterwit.stagemgrscan.scan.OutcomeMapper
import org.theaterwit.stagemgrscan.scan.PairingCode
import org.theaterwit.stagemgrscan.scan.TicketCode
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Contract: the device token, pairing token and ticket token are secrets. No result,
 * model, exception or toString the app produces on these paths may contain one.
 */
class SecretsNeverShownTest {
    private val server = MockWebServer()
    private val secrets = listOf(DocExamples.DEVICE_TOKEN, DocExamples.PAIRING_TOKEN, DocExamples.TICKET_TOKEN)
    private val scannedAt = OffsetDateTime.parse(DocExamples.SCANNED_AT)

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun api(scope: TestScope) = MockServerFixture.api(scope, server.url(MOUNT).toString())

    private fun assertNoSecret(what: Any?) {
        val text = what.toString()
        for (secret in secrets) {
            assertFalse("Found a secret in: $text", text.contains(secret))
        }
    }

    private fun assertNoSecretIn(error: Throwable) {
        var current: Throwable? = error
        while (current != null) {
            assertNoSecret(current.message)
            assertNoSecret(current)
            current = current.cause
        }
    }

    @Test
    fun `a successful pairing result does not show the device token`() = runTest {
        respond(server, 201, DocExamples.PAIRING_CREATED)

        val result = api(this).pair(server.url(MOUNT).toString(), DocExamples.PAIRING_TOKEN)

        assertNoSecret(result)
        assertNoSecret((result as ApiResult.Success).value)
    }

    @Test
    fun `a malformed pairing answer that holds the device token does not repeat it`() = runTest {
        respond(server, 201, """{ "device_token": "${DocExamples.DEVICE_TOKEN}", "device": "not an object" }""")

        assertNoSecret(api(this).pair(server.url(MOUNT).toString(), DocExamples.PAIRING_TOKEN))
    }

    @Test
    fun `error results do not show any token sent`() = runTest {
        val api = api(this)
        respond(server, 401, DocExamples.UNAUTHORIZED)
        assertNoSecret(api.scan(DocExamples.TICKET_URL, DocExamples.CLIENT_SCAN_ID, scannedAt))
        respond(server, 422, DocExamples.PAIRING_FAILED)
        assertNoSecret(api.pair(server.url(MOUNT).toString(), DocExamples.PAIRING_TOKEN))
        respond(server, 429, DocExamples.RATE_LIMITED)
        assertNoSecret(api.scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, scannedAt))
        respond(server, 200, "not json ${DocExamples.TICKET_TOKEN}")
        assertNoSecret(api.scan(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, scannedAt))
    }

    @Test
    fun `an unreachable result and its cause do not show any token`() = runTest {
        val base = server.url(MOUNT).toString()
        server.close()
        val api = MockServerFixture.api(this, base)

        for (result in listOf(
            api.status(),
            api.scan(DocExamples.TICKET_URL, DocExamples.CLIENT_SCAN_ID, scannedAt),
            api.pair(base, DocExamples.PAIRING_TOKEN),
        )) {
            assertNoSecret(result)
            assertNoSecretIn((result as ApiResult.Unreachable).cause)
        }
    }

    @Test
    fun `request models do not show the tokens they carry`() {
        val scan = ScanRequest(DocExamples.TICKET_TOKEN, DocExamples.CLIENT_SCAN_ID, DocExamples.SCANNED_AT)
        assertNoSecret(scan)
        assertNoSecret(BatchRequest(listOf(scan)))
        assertNoSecret(PairingRequest(DocExamples.PAIRING_TOKEN))
        assertNoSecret(PairingPayload(1, DocExamples.SERVER, DocExamples.PAIRING_TOKEN))
    }

    @Test
    fun `scan layer values do not show the tokens they were built from`() {
        assertNoSecret(TicketCode.parse(DocExamples.TICKET_URL))
        assertNoSecret(PairingCode.parse(DocExamples.PAIRING_QR))
        assertNoSecret(OfflineJudge.judge(DocExamples.TICKET_URL, null, emptySet(), Instant.EPOCH))
        assertNoSecret(OutcomeMapper.toVerdict(ApiJson.decodeFromString(ScanOutcome.serializer(), DocExamples.ADMITTED_RESERVED)))
    }

    @Test
    fun `a bad base URL error does not show the base URL's secrets`() {
        try {
            ApiEndpoints.resolve("not a url ${DocExamples.DEVICE_TOKEN}", ApiEndpoints.STATUS)
            org.junit.Assert.fail("A base URL that is not http(s) must be refused")
        } catch (e: IllegalArgumentException) {
            assertNoSecretIn(e)
        }
    }
}
