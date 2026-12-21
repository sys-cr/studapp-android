// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Places of course dates are checked where they enter the app. */
class EventPlaceTest {

    @Test
    fun `a place with coordinates and an https link is kept`() {
        val place = EventPlace.of("Geb. 1101 · A310", 52.3822, 9.7178, "https://example.org/finder?r=a310")

        assertEquals("Geb. 1101 · A310", place?.name)
        assertEquals(52.3822, place?.latitude)
        assertEquals(9.7178, place?.longitude)
        assertEquals("https://example.org/finder?r=a310", place?.link)
    }

    @Test
    fun `only https links are kept`() {
        listOf("http://example.org/a", "javascript:alert(1)", "https://user@example.org/", "https:///x", "https://a b")
            .forEach { assertNull(EventPlace.of("A", null, null, it)?.link, it) }
    }

    @Test
    fun `coordinates out of range or alone are dropped`() {
        assertNull(EventPlace.of("A", 123.0, 9.7, null)?.latitude)
        assertNull(EventPlace.of("A", 52.0, 181.0, null)?.longitude)
        assertNull(EventPlace.of("A", 52.0, null, null)?.latitude)
        assertNull(EventPlace.of("A", 123.0, 9.7, null)?.mapsUri)
    }

    @Test
    fun `a place needs a name`() {
        assertNull(EventPlace.of("  ", 52.0, 9.0, null))
        assertNull(EventPlace.of(null, 52.0, 9.0, null))
        assertEquals("B", EventPlace.of(" B ", null, null, null)?.name)
    }

    @Test
    fun `the map link carries only the coordinates and the name`() {
        val place = EventPlace.of("Geb. 1101 A310", 52.3822, 9.7178, "https://example.org/x")

        assertEquals("geo:52.3822,9.7178?q=52.3822,9.7178(Geb.%201101%20A310)", place?.mapsUri)
        assertNull(EventPlace.of("A", null, null, null)?.mapsUri)
    }

    @Test
    fun `a free-text room becomes a map search`() {
        assertEquals(
            "geo:0,0?q=Musterstra%C3%9Fe%201%2C%2012345%20Musterstadt",
            EventPlace.mapsSearchUri("  Musterstraße 1, 12345 Musterstadt "),
        )
        assertEquals("geo:0,0?q=A%2B%26B%3F%23", EventPlace.mapsSearchUri("A+&B?#"))
    }

    @Test
    fun `a free-text room without content gets no search`() {
        listOf(null, "", "   ", "\n").forEach { assertNull(EventPlace.mapsSearchUri(it), it.toString()) }
    }
}
