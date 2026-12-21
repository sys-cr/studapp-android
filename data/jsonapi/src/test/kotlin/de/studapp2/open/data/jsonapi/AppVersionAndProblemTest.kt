// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The anonymous X-App-Version header and reportable errors. */
class AppVersionAndProblemTest {

    private val base = "https://studip.example.org/jsonapi.php/v1"

    private fun httpReturning(status: HttpStatusCode, body: String): Pair<HttpClient, MutableList<String?>> {
        val versions = mutableListOf<String?>()
        val engine = MockEngine { request ->
            versions += request.headers["X-App-Version"]
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/vnd.api+json"))
        }
        val http = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return http to versions
    }

    @Test
    fun `every request carries the injected app version`() = runTest {
        val (http, versions) = httpReturning(HttpStatusCode.OK, """{"data":{"type":"x","id":"1","attributes":{}}}""")
        val api = JsonApiClient(base, tokenProvider = { "t" }, appVersion = "1.4.0", httpClient = http)

        api.fetchOne("/users/me") { it }

        assertEquals(listOf("1.4.0"), versions)
    }

    @Test
    fun `no app-version header when none is injected`() = runTest {
        val (http, versions) = httpReturning(HttpStatusCode.OK, """{"data":{"type":"x","id":"1","attributes":{}}}""")
        val api = JsonApiClient(base, tokenProvider = { "t" }, httpClient = http)

        api.fetchOne("/users/me") { it }

        assertEquals(listOf<String?>(null), versions)
    }

    @Test
    fun `a server error with a reference reaches the problem hook`() = runTest {
        val (http, _) = httpReturning(
            HttpStatusCode.InternalServerError,
            """{"errors":[{"id":"0011223344","status":"500","title":"down"}]}""",
        )
        var reported: JsonApiServerProblem? = null
        val api = JsonApiClient(
            base,
            tokenProvider = { "t" },
            onProblem = { problem, _ -> reported = problem },
            httpClient = http,
        )

        runCatching { api.fetchOne("/users/me") { it } }

        assertEquals(500, reported?.status)
        assertEquals("0011223344", reported?.reference)
    }

    @Test
    fun `a correct rejection is not reported as a problem`() = runTest {
        val (http, _) = httpReturning(
            HttpStatusCode.Forbidden,
            """{"errors":[{"status":"403","code":"app-connect-wrong-client"}]}""",
        )
        var called = false
        val api = JsonApiClient(base, tokenProvider = { "t" }, onProblem = { _, _ -> called = true }, httpClient = http)

        runCatching { api.fetchOne("/users/me") { it } }

        assertTrue(!called)
    }

    // ── Pure error classification (AppConnectErrors) ────────────────────────

    private fun error(status: Int, code: String? = null, id: String? = null) =
        JsonApiException(status, listOf(JsonApiErrorObject(status = status.toString(), code = code, id = id)))

    @Test
    fun `the ten-hex id becomes the reference`() {
        assertEquals("a1b2c3d4e5", AppConnectErrors.reference(error(500, id = "a1b2c3d4e5")))
    }

    @Test
    fun `a differently shaped id is not a reference`() {
        assertNull(AppConnectErrors.reference(error(500, id = "not-a-reference")))
        assertNull(AppConnectErrors.reference(error(500, id = "abc")))
    }

    @Test
    fun `a 5xx is a reportable problem, a 401 and a 404 are not`() {
        assertEquals(500, AppConnectErrors.reportableProblem(error(500))?.status)
        assertNull(AppConnectErrors.reportableProblem(error(401)))
        assertNull(AppConnectErrors.reportableProblem(error(429)))
        assertNull(AppConnectErrors.reportableProblem(error(404)))
    }

    @Test
    fun `a plugin validation error is reportable, a policy rejection is not`() {
        val problem = AppConnectErrors.reportableProblem(error(422, code = "app-connect-invalid", id = "deadbeef00"))
        assertEquals(422, problem?.status)
        assertEquals("deadbeef00", problem?.reference)
        assertNull(AppConnectErrors.reportableProblem(error(404, code = "app-connect-feature-off")))
        assertNull(AppConnectErrors.reportableProblem(error(409, code = "app-connect-already-registered")))
    }

    @Test
    fun `an outage is reportable only when the plugin itself answered`() {
        for (status in listOf(502, 503, 504)) {
            assertNull(AppConnectErrors.reportableProblem(error(status)))
            assertNull(AppConnectErrors.reportableProblem(error(status, code = "maintenance")))
            val problem = AppConnectErrors.reportableProblem(error(status, code = "app-connect-unavailable"))
            assertEquals("app-connect-unavailable", problem?.code)
        }
    }

    @Test
    fun `only a plugin code of bounded length is shown`() {
        assertNull(AppConnectErrors.reportableProblem(error(500, code = "SQLSTATE[42S02]"))?.code)
        assertNull(AppConnectErrors.reportableProblem(error(500, code = "app-connect-" + "x".repeat(200)))?.code)
        assertNull(AppConnectErrors.reportableProblem(error(500, code = "app-connect-a b"))?.code)
        assertEquals("app-connect-x", AppConnectErrors.reportableProblem(error(500, code = "app-connect-x"))?.code)
    }
}
