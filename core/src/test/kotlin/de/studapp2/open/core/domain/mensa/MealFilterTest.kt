// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.mensa

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

/**
 * The lunch filter decides on the serving counter, not the price. Category
 * names below are the real ones: one canteen's own counters, and the shortened
 * forms OpenMensa actually delivers for the ones containing an "&"
 * (PASTA & FRIENDS arrives as "FRIENDS").
 */
class MealFilterTest {

    private fun meal(name: String, category: String) = Meal(
        id = name.hashCode(),
        name = name,
        category = category,
        notes = emptyList(),
        prices = mapOf("students" to 2.0, "others" to 2.2),
    )

    @Test
    fun `keeps every lunch counter, whatever it charges`() {
        // Same prices on every one of these: the counter decides, not the price.
        listOf(
            "PASTA & FRIENDS",
            "FLEISCH & MEER",
            "VEGGIE & VEGAN",
            "EVERGREENS",
            "QUERBEET",
            "SÜSSE ECKE",
        ).forEach { counter ->
            assertTrue(meal("Gericht", counter).isLunchDish, counter)
        }
    }

    @Test
    fun `keeps the shortened counter names OpenMensa delivers`() {
        listOf("FRIENDS", "MEER", "VEGAN").forEach { counter ->
            assertTrue(meal("Gericht", counter).isLunchDish, counter)
        }
    }

    @Test
    fun `drops the cafe counters`() {
        listOf(
            "Brötchen",
            "Kuchen und Gebäck",
            "Snacks",
            "Bagels",
            "Laugengebäck",
            "Croissants",
        ).forEach { counter ->
            assertFalse(meal("Café-Ware", counter).isLunchDish, counter)
        }
    }

    /** Unknown counter names are dishes we have never seen; showing one item
     *  too many beats hiding a main course. */
    @Test
    fun `keeps unknown counters`() {
        listOf("Klassiker", "Angebot 1", "Tagesgericht", "", "Wok").forEach { counter ->
            assertTrue(meal("Gericht", counter).isLunchDish, counter)
        }
    }

    /** "kuchen" is not a blocked fragment, so a Pfannkuchen counter survives. */
    @Test
    fun `does not mistake a pancake counter for the cake counter`() {
        assertTrue(meal("Apfelpfannkuchen", "Pfannkuchen").isLunchDish)
    }

    @Test
    fun `menu exposes only the dishes`() {
        val menu = MensaDayMenu(
            canteenId = 7,
            date = LocalDate.of(2026, 8, 24),
            closed = false,
            meals = listOf(
                meal("Baguettebrötchen mit Ei", "Brötchen"),
                meal("Hausgemachte Pasta, cremige Tomatensauce", "FRIENDS"),
                meal("Amerikaner", "Kuchen und Gebäck"),
                meal("Caramell & Cream Dessert", "SÜSSE ECKE"),
            ),
        )
        assertEquals(
            listOf("Hausgemachte Pasta, cremige Tomatensauce", "Caramell & Cream Dessert"),
            menu.dishes.map { it.name },
        )
        assertEquals(2, (menu.state as MensaDayMenu.State.Open).meals.size)
    }

    @Test
    fun `a cafe-only location reports no menu instead of listing the pastries`() {
        // Cafeteria Herrenhausen serves 167 filled rolls and no dish; answering
        // "what is there for lunch" with that list is worse than saying nothing.
        val menu = MensaDayMenu(
            canteenId = 15,
            date = LocalDate.of(2026, 8, 28),
            closed = false,
            meals = List(167) { meal("Baguettebrötchen $it", "Brötchen") },
        )
        assertTrue(menu.dishes.isEmpty())
        assertEquals(MensaDayMenu.State.NoPlan, menu.state)
    }

    @Test
    fun `a closed day stays closed`() {
        val menu = MensaDayMenu(
            canteenId = 6,
            date = LocalDate.of(2026, 8, 22),
            closed = true,
            meals = emptyList(),
        )
        assertEquals(MensaDayMenu.State.Closed, menu.state)
    }
}
