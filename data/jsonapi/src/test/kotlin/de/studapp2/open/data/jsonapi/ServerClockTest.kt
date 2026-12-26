// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** The difference between the server's clock and the device's, from the `Date` header. */
class ServerClockTest {
    private fun clientReturning(date: String?): JsonApiClient {
        val type = HttpHeaders.ContentType to listOf("application/vnd.api+json")
        val headers = listOfNotNull(type, date?.let { HttpHeaders.Date to listOf(it) })
        val engine = MockEngine { respond(USER, headers = headersOf(*headers.toTypedArray())) }
        return JsonApiClient(
            baseUrl = "https://studip.example.org/jsonapi.php/v1",
            tokenProvider = { "t" },
            httpClient = HttpClient(engine) { install(ContentNegotiation) { json(Json) } },
        )
    }

    @Test
    fun `a server an hour behind the device is told from its answer`() = runTest {
        val date = ZonedDateTime.now(ZoneOffset.UTC).minusHours(1).format(DateTimeFormatter.RFC_1123_DATE_TIME)

        val offset = clientReturning(date).serverClockOffset()

        assertTrue(offset in -3_660L..-3_540L, "offset $offset")
    }

    @Test
    fun `without a usable time the clocks count as equal`() = runTest {
        assertEquals(0, clientReturning(null).serverClockOffset())
        assertEquals(0, clientReturning("yesterday").serverClockOffset())
    }

    private companion object {
        const val USER = """{"data":{"type":"users","id":"u1","attributes":{}}}"""
    }
}
