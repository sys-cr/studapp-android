// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.connect.AccessRefusal
import de.studapp2.open.core.connect.DeviceIdentity
import de.studapp2.open.core.connect.RegistrationOutcome
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Which failed requests reach the person, on every way a request can take. */
class ProblemNoticeScopeTest {

    private val base = "https://studip.example.org/jsonapi.php/v1"
    private val problems = mutableListOf<JsonApiServerProblem>()
    private val refusals = mutableListOf<Pair<AccessRefusal, Long>>()
    private var stamp = 1L
    private var requests = 0

    private fun failure(status: Int, code: String? = null, id: String = "0011223344") =
        HttpStatusCode.fromValue(status) to
            """{"errors":[{"id":"$id","status":"$status"${code?.let { ""","code":"$it"""" }.orEmpty()}}]}"""

    /** Answers with [answers] in turn, the last one for good. */
    private fun client(vararg answers: Pair<HttpStatusCode, String>, onRequest: () -> Unit = {}): JsonApiClient {
        val engine = MockEngine {
            onRequest()
            val (status, body) = answers[minOf(requests++, answers.size - 1)]
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/vnd.api+json"))
        }
        return JsonApiClient(
            base,
            tokenProvider = { "t" },
            onAccessRefused = { refusal, sentUnder -> refusals += refusal to sentUnder },
            onProblem = { problem, _ -> problems += problem },
            sessionStamp = { stamp },
            httpClient = HttpClient(engine) {
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            },
        )
    }

    private val emptyList = HttpStatusCode.OK to """{"data":[]}"""

    private val softRoutes: Map<String, suspend (JsonApiClient) -> Unit> = mapOf(
        "getJsonObject" to { api -> assertNull(api.getJsonObject("/x")) },
        "getJsonObjectOnce" to { api -> assertNull(api.getJsonObjectOnce("/x").body) },
        "postForJsonObject" to { api -> assertNull(api.postForJsonObject("/x", "{}")) },
        "uploadMultipart" to { api ->
            assertFalse(api.uploadMultipart("/x", "a.txt", "text/plain", 1) { "a".byteInputStream() })
        },
        "fetchBoundedDocument" to { api ->
            assertTrue(runCatching { api.fetchBoundedDocument("/x", maxBytes = 10_000) }.isFailure)
        },
    )

    @Test
    fun `routes that degrade quietly still report code and reference`() = runTest {
        for ((name, call) in softRoutes) {
            problems.clear()
            call(client(failure(500, "app-connect-error")))
            assertEquals(listOf(JsonApiServerProblem(500, "app-connect-error", "0011223344")), problems, name)
        }
    }

    @Test
    fun `routes that degrade quietly still end a refused session`() = runTest {
        for ((name, call) in softRoutes) {
            refusals.clear()
            call(client(failure(403, "app-connect-access-privileged")))
            assertEquals(listOf(AccessRefusal.PRIVILEGED to 1L), refusals, name)
        }
        assertEquals(emptyList<JsonApiServerProblem>(), problems)
    }

    @Test
    fun `a refusal carries the session its request was sent under`() = runTest {
        // The next person signs in while the answer is under way.
        val api = client(failure(403, "app-connect-access-blocked"), onRequest = { stamp = 2L })
        runCatching { api.fetchOne("/users/me") { it } }
        assertEquals(listOf(AccessRefusal.BLOCKED to 1L), refusals)
    }

    @Test
    fun `a refused page size is not reported when the smaller one works`() = runTest {
        val api = client(failure(500), emptyList)
        api.withNegotiatedPageSize { size -> api.fetchAllWithIncluded("/users/1/inbox", pageSize = size) }
        assertEquals(2, requests)
        assertEquals(emptyList<JsonApiServerProblem>(), problems)
    }

    @Test
    fun `a call that fails at both page sizes is reported once`() = runTest {
        val api = client(failure(500, id = "aaaaaaaaaa"), failure(500, id = "bbbbbbbbbb"))
        val outcome = runCatching {
            api.withNegotiatedPageSize { size -> api.fetchAllWithIncluded("/users/1/inbox", pageSize = size) }
        }
        assertTrue(outcome.isFailure)
        assertEquals(listOf("bbbbbbbbbb"), problems.map { it.reference })
    }

    @Test
    fun `the device registration reports its last try only`() = runTest {
        val device = DeviceIdentity("id", "Pixel 8")
        fun registrar(api: JsonApiClient) = DeviceRegistrationClient(api, pause = {}, log = {})

        val healed = registrar(client(failure(500), HttpStatusCode.Created to "{}")).register(device)
        assertEquals(RegistrationOutcome.Registered, healed)
        requests = 0
        val bound = registrar(client(failure(409, "app-connect-already-registered"))).register(device)
        assertEquals(RegistrationOutcome.AlreadyRegistered, bound)
        assertEquals(emptyList<JsonApiServerProblem>(), problems)

        requests = 0
        assertEquals(RegistrationOutcome.Failed, registrar(client(failure(500))).register(device))
        assertEquals(1, problems.size)
    }

    @Test
    fun `a web login without a ticket is not reported, the browser opens anyway`() = runTest {
        assertNull(WebLoginTicketClient(client(failure(500)), base).ticketUrl("app-connect/web-login", null))
        assertEquals(emptyList<JsonApiServerProblem>(), problems)
    }

    @Test
    fun `quiet work stays quiet inside and out, a refusal still counts`() = runTest {
        val api = client(failure(500), failure(500), failure(403, "app-connect-access-blocked"))
        withoutProblemNotices {
            holdingProblemNotices(failed = { true }) { api.getJsonObject("/x") }
            api.getJsonObject("/x")
            api.getJsonObject("/x")
        }
        assertEquals(emptyList<JsonApiServerProblem>(), problems)
        assertEquals(1, refusals.size)
    }

    @Test
    fun `a scope names the coroutines waiting for its results`() = runTest {
        val outer = currentCoroutineContext()[Job]
        holdingProblemNotices {
            val middle = currentCoroutineContext()[Job]
            withoutProblemNotices {
                assertEquals(listOf(outer, middle), currentCoroutineContext()[ProblemNoticeScope]?.callers)
            }
        }
    }
}
