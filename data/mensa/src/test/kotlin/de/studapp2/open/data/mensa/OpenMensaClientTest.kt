// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.mensa

import de.studapp2.open.core.domain.mensa.MensaException
import de.studapp2.open.core.domain.mensa.MensaPlanDay
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

class OpenMensaClientTest {
    private val monday = LocalDate.of(2026, 9, 28)
    private val friday = monday.plusDays(4)
    private val requests = mutableListOf<HttpRequestData>()

    private fun TestScope.client(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): OpenMensaClient {
        val engine = MockEngine { request ->
            synchronized(requests) { requests += request }
            handler(request)
        }
        return OpenMensaClient(
            httpClient = HttpClient(engine),
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
    }

    private fun MockRequestHandleScope.json(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
        extra: List<Pair<String, String>> = emptyList(),
    ) = respond(
        content = body,
        status = status,
        headers = headersOf(
            *(listOf(HttpHeaders.ContentType to ContentType.Application.Json.toString()) + extra)
                .map { (k, v) -> k to listOf(v) }.toTypedArray(),
        ),
    )

    private fun days(vararg dates: Pair<LocalDate, Boolean>) =
        dates.joinToString(",", "[", "]") { (d, closed) -> """{"date":"$d","closed":$closed}""" }

    // MARK: days list

    @Test
    fun `days list asks once from the start date and keeps the range`() = runTest {
        val c = client {
            json(days(monday to false, monday.plusDays(1) to true, monday.plusDays(7) to false))
        }

        val plan = c.planDays(7, monday, friday)

        assertEquals(
            listOf(MensaPlanDay(monday, closed = false), MensaPlanDay(monday.plusDays(1), closed = true)),
            plan,
        )
        assertEquals(1, requests.size)
        assertEquals("/api/v2/canteens/7/days", requests.single().url.encodedPath)
        assertEquals("2026-09-28", requests.single().url.parameters["start"])
    }

    @Test
    fun `days list follows the pages until the range is covered`() = runTest {
        val c = client { request ->
            when (request.url.parameters["page"]) {
                null -> json(days(monday to false, monday.plusDays(1) to false), extra = listOf("X-Total-Pages" to "3"))
                "2" -> json(days(monday.plusDays(2) to false, friday to true), extra = listOf("X-Total-Pages" to "3"))
                else -> error("page 3 is beyond the range")
            }
        }

        val plan = c.planDays(7, monday, friday)

        assertEquals(listOf(monday, monday.plusDays(1), monday.plusDays(2), friday), plan.map { it.date })
        assertEquals(2, requests.size)
    }

    @Test
    fun `days list stops at the last page`() = runTest {
        val c = client { json(days(monday to false), extra = listOf("X-Total-Pages" to "1")) }

        assertEquals(listOf(MensaPlanDay(monday, false)), c.planDays(7, monday, friday))
        assertEquals(1, requests.size)
    }

    @Test
    fun `no content or unknown canteen means no planned days`() = runTest {
        val noContent = client { json("", HttpStatusCode.NoContent) }
        assertTrue(noContent.planDays(7, monday, friday).isEmpty())
        val notFound = client { json("", HttpStatusCode.NotFound) }
        assertTrue(notFound.planDays(7, monday, friday).isEmpty())
    }

    @Test
    fun `unreadable days list is malformed`() = runTest {
        val c = client { json("""{"error":"nope"}""") }
        assertThrows<MensaException.Malformed> { c.planDays(7, monday, friday) }
    }

    // MARK: meals and canteen

    @Test
    fun `meals of a day decode`() = runTest {
        val c = client {
            json("""[{"id":1,"name":"Curry","category":"VEGAN","notes":["vegan"],"prices":{"students":2.1}}]""")
        }

        val meals = c.meals(6, monday)

        assertEquals("Curry", meals.single().name)
        assertEquals("/api/v2/canteens/6/days/2026-09-28/meals", requests.single().url.encodedPath)
    }

    @Test
    fun `missing meals collapse to an empty plan`() = runTest {
        assertTrue(client { json("", HttpStatusCode.NotFound) }.meals(8, monday).isEmpty())
        assertTrue(client { json("", HttpStatusCode.NoContent) }.meals(8, monday).isEmpty())
    }

    @Test
    fun `canteen decodes and a missing canteen is malformed`() = runTest {
        assertEquals("Hauptmensa", client { json("""{"id":7,"name":"Hauptmensa"}""") }.canteen(7).name)
        assertThrows<MensaException.Malformed> { client { json("", HttpStatusCode.NotFound) }.canteen(7) }
    }

    @Test
    fun `server error throws its status`() = runTest {
        val c = client { json("boom", HttpStatusCode.InternalServerError) }
        val error = assertThrows<MensaException.Http> { c.meals(6, monday) }
        assertEquals(500, error.status)
    }

    @Test
    fun `transport failure is reported as transport`() = runTest {
        val c = client { throw java.io.IOException("offline") }
        assertThrows<MensaException.Transport> { c.meals(6, monday) }
    }

    @Test
    fun `requests carry nothing but the accept header`() = runTest {
        client { json("[]") }.meals(6, monday)

        val headers = requests.single().headers
        assertEquals("application/json", headers[HttpHeaders.Accept])
        assertEquals(null, headers[HttpHeaders.Authorization])
        assertEquals(null, headers[HttpHeaders.Cookie])
    }

    // MARK: rate limit

    @Test
    fun `429 is retried after Retry-After and then succeeds`() = runTest {
        var calls = 0
        val c = client {
            calls++
            if (calls == 1) json("", HttpStatusCode.TooManyRequests, listOf("Retry-After" to "2")) else json("[]")
        }

        val started = testScheduler.currentTime
        assertTrue(c.meals(6, monday).isEmpty())

        assertEquals(2, calls)
        assertEquals(2_000L, testScheduler.currentTime - started)
    }

    @Test
    fun `a long Retry-After is capped at three seconds`() = runTest {
        var calls = 0
        val c = client {
            calls++
            if (calls == 1) json("", HttpStatusCode.TooManyRequests, listOf("Retry-After" to "120")) else json("[]")
        }

        val started = testScheduler.currentTime
        c.meals(6, monday)

        assertEquals(3_000L, testScheduler.currentTime - started)
    }

    @Test
    fun `429 gives up after two retries`() = runTest {
        val c = client { json("", HttpStatusCode.TooManyRequests) }

        val error = assertThrows<MensaException.Http> { c.meals(6, monday) }

        assertEquals(429, error.status)
        assertEquals(1 + OpenMensaClient.MAX_RETRIES, requests.size)
    }

    @Test
    fun `back-off without Retry-After doubles and stays capped`() {
        assertEquals(500L, OpenMensaClient.retryDelayMillis(null, 0))
        assertEquals(1_000L, OpenMensaClient.retryDelayMillis("soon", 1))
        assertEquals(1_500L, OpenMensaClient.retryDelayMillis(" 1.5 ", 0))
        assertEquals(500L, OpenMensaClient.retryDelayMillis("-4", 0))
        assertEquals(500L, OpenMensaClient.retryDelayMillis("Infinity", 0))
        assertEquals(500L, OpenMensaClient.retryDelayMillis("NaN", 0))
        assertEquals(3_000L, OpenMensaClient.retryDelayMillis(null, 5))
    }

    @Test
    fun `at most three requests are in flight at once`() = runTest {
        val inFlight = AtomicInteger()
        val peak = AtomicInteger()
        val c = client {
            val now = inFlight.incrementAndGet()
            peak.accumulateAndGet(now) { a, b -> maxOf(a, b) }
            delay(50)
            inFlight.decrementAndGet()
            json("[]")
        }

        (0L until 10L).map { async { c.meals(6, monday.plusDays(it)) } }.awaitAll()

        assertEquals(10, requests.size)
        assertEquals(OpenMensaClient.MAX_CONCURRENT_REQUESTS, peak.get())
    }
}
