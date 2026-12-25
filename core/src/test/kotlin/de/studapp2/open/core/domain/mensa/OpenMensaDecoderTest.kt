// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.mensa

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate

class OpenMensaDecoderTest {
    @Test
    fun `decodes meal notes category and prices`() {
        val meals = OpenMensaDecoder.decodeMeals(
            """[{"id":42,"name":"Gemüse-Curry","category":"VEGAN",
                "notes":["vegan","mit Knoblauch"],
                "prices":{"students":2.1,"employees":3.5}}]""",
        )
        assertEquals(1, meals.size)
        assertEquals(42, meals[0].id)
        assertEquals("VEGAN", meals[0].category)
        assertEquals(listOf("vegan", "mit Knoblauch"), meals[0].notes)
        assertEquals(2.1, meals[0].prices["students"])
        assertEquals(3.5, meals[0].prices["employees"])
    }

    @Test
    fun `prices map handles missing and null keys`() {
        val meals = OpenMensaDecoder.decodeMeals(
            """[{"id":1,"name":"Eintopf","category":"FRIENDS","notes":[],
                "prices":{"students":2,"employees":3.8,"pupils":null}}]""",
        )
        val prices = meals[0].prices
        assertEquals(2.0, prices["students"])
        assertEquals(3.8, prices["employees"])
        assertNull(prices["pupils"]) // null → no price
        assertNull(prices["others"]) // absent
        assertEquals(2, prices.size)
    }

    @Test
    fun `meal missing optional fields default to empty`() {
        val meals = OpenMensaDecoder.decodeMeals("""[{"id":7,"name":"Tagessuppe","prices":{}}]""")
        assertEquals("", meals[0].category)
        assertTrue(meals[0].notes.isEmpty())
        assertTrue(meals[0].prices.isEmpty())
    }

    @Test
    fun `empty meals returns empty list`() {
        assertTrue(OpenMensaDecoder.decodeMeals("[]").isEmpty())
    }

    @Test
    fun `malformed meals throws`() {
        assertThrows<MensaException.Malformed> { OpenMensaDecoder.decodeMeals("""{"not":"an array"}""") }
    }

    @Test
    fun `days list decodes date and closed flag`() {
        val days = OpenMensaDecoder.decodeDays(
            """[{"date":"2026-06-10","closed":true},{"date":"2026-06-11","closed":false}]""",
        )
        assertEquals(
            listOf(
                MensaPlanDay(LocalDate.of(2026, 6, 10), closed = true),
                MensaPlanDay(LocalDate.of(2026, 6, 11), closed = false),
            ),
            days,
        )
        assertTrue(days[0].closed)
        assertFalse(days[1].closed)
    }

    @Test
    fun `malformed days list throws`() {
        assertThrows<MensaException.Malformed> { OpenMensaDecoder.decodeDays("""{"date":"2026-06-10"}""") }
        assertThrows<MensaException.Malformed> {
            OpenMensaDecoder.decodeDays("""[{"date":"10.06.2026","closed":false}]""")
        }
    }

    @Test
    fun `decodes canteen name and city`() {
        val json = """{"id":6,"name":"Hauptmensa Musterstadt","city":"Musterstadt"}"""
        val canteen = OpenMensaDecoder.decodeCanteen(json)
        assertEquals(6, canteen.id)
        assertEquals("Hauptmensa Musterstadt", canteen.name)
        assertEquals("Musterstadt", canteen.city)
    }

    @Test
    fun `decodes canteen with blank city as null`() {
        val canteen = OpenMensaDecoder.decodeCanteen("""{"id":7,"name":"Nebenmensa","city":""}""")
        assertNull(canteen.city)
    }

    @Test
    fun `malformed canteen throws`() {
        assertThrows<MensaException.Malformed> { OpenMensaDecoder.decodeCanteen("[]") }
    }

    @Test
    fun `day menu state machine`() {
        val open = MensaDayMenu(
            6,
            LocalDate.of(2026, 6, 10),
            closed = false,
            meals = listOf(
                Meal(1, "x", "", emptyList(), emptyMap()),
            ),
        )
        assertTrue(open.state is MensaDayMenu.State.Open)
        val closed = open.copy(closed = true)
        assertEquals(MensaDayMenu.State.Closed, closed.state)
        val noPlan = open.copy(meals = emptyList())
        assertEquals(MensaDayMenu.State.NoPlan, noPlan.state)
    }
}
