// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The places route as the app-connect contract defines it. */
class EventPlacesClientTest {

    private val base = "https://studip.example.org/jsonapi.php/v1"
    private val route = "app-connect/course-dates/places"

    private fun client(
        status: HttpStatusCode = HttpStatusCode.OK,
        body: (Url) -> String,
    ): Pair<EventPlacesClient, List<Url>> {
        val seen = mutableListOf<Url>()
        val engine = MockEngine { request ->
            seen += request.url
            respond(body(request.url), status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val api = JsonApiClient(base, tokenProvider = { "t" }, httpClient = HttpClient(engine))
        return EventPlacesClient(api) to seen
    }

    @Test
    fun `a date's places come back with name, coordinates and link`() = runTest {
        val (places, seen) = client {
            """{"data":[{"dateId":"d1","places":[{"name":"Geb. 1101 · A310",
               "coordinates":{"lat":52.3822,"lon":9.7178},"link":"https://studip.example.org/rooms/a310"}]}]}"""
        }

        val result = places.places(route, listOf("d1"))

        val place = result.getValue("d1").single()
        assertEquals("Geb. 1101 · A310", place.name)
        assertEquals(52.3822, place.latitude)
        assertEquals("https://studip.example.org/rooms/a310", place.link)
        val url = seen.single()
        assertEquals("/jsonapi.php/v1/app-connect/course-dates/places", url.encodedPath)
        assertEquals("d1", url.parameters["filter[ids]"])
    }

    @Test
    fun `ids are asked in batches of fifty`() = runTest {
        val (places, seen) = client { """{"data":[]}""" }

        places.places(route, (0 until 120).map { "d$it" })

        assertEquals(listOf(50, 50, 20), seen.map { it.parameters["filter[ids]"].orEmpty().split(",").size })
    }

    @Test
    fun `a site without the route answers nothing instead of failing`() = runTest {
        val (places, _) = client(HttpStatusCode.NotFound) { """{"errors":[{"status":"404"}]}""" }

        assertTrue(places.places(route, listOf("d1")).isEmpty())
    }

    @Test
    fun `broken entries and places are skipped, unsafe values dropped`() {
        val decoded = EventPlacesClient.decode(
            Json.parseToJsonElement(
                """{"data":[
                  {"places":[{"name":"no date"}]},
                  {"dateId":7,"places":[]},
                  {"dateId":"d1","places":[{"name":"  "},{"name":"B","link":"http://x.example/b",
                    "coordinates":{"lat":"52","lon":9}},{"name":"C","coordinates":{"lat":95,"lon":9}}]},
                  {"dateId":"d2"}
                ]}""",
            ).jsonObject,
        )

        assertEquals(setOf("d1", "d2"), decoded.keys)
        assertEquals(listOf("B", "C"), decoded.getValue("d1").map { it.name })
        assertNull(decoded.getValue("d1")[0].link)
        assertNull(decoded.getValue("d1")[0].latitude)
        assertNull(decoded.getValue("d1")[1].latitude)
        assertTrue(decoded.getValue("d2").isEmpty())
        assertTrue(EventPlacesClient.decode(Json.parseToJsonElement("""{"data":{}}""").jsonObject).isEmpty())
    }
}
