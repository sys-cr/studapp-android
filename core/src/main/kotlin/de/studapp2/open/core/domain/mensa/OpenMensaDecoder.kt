// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.mensa

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * Pure decoder for the OpenMensa API v2 wire format.
 *
 * Side-effect-free and platform-neutral so the brittle parsing is unit-tested
 * and shared by any transport (Ktor today, a proxy later). No networking.
 * Platform-identical logic to the iOS `OpenMensaDecoder`.
 *
 * Endpoints decoded:
 *   GET /canteens/{id}/days?start=YYYY-MM-DD    → [ { date, closed }, … ]
 *   GET /canteens/{id}/days/{YYYY-MM-DD}/meals  → [ meal, … ]
 *   GET /canteens/{id}                          → { id, name, city, … }
 */
object OpenMensaDecoder {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * Decodes a `…/days?start=…` page into the planned days. A day missing from
     * the list has no plan; the list itself says only whether a planned day is
     * closed.
     */
    fun decodeDays(body: String): List<MensaPlanDay> = runCatching {
        json.decodeFromString<List<DayWire>>(body).map { MensaPlanDay(LocalDate.parse(it.date), it.closed) }
    }.getOrElse { throw MensaException.Malformed }

    /**
     * Decodes a `…/days/{date}/meals` response into domain [Meal]s. Tolerates
     * the feed's quirks: prices is an open map whose values may be `null` or
     * absent (dropped, not errored), supplied as ints or decimals.
     */
    fun decodeMeals(body: String): List<Meal> = runCatching { json.decodeFromString<List<MealWire>>(body) }
        .getOrElse { throw MensaException.Malformed }
        .map { it.toDomain() }

    /** Decodes a `/canteens/{id}` response into a [Canteen]. */
    fun decodeCanteen(body: String): Canteen = runCatching { json.decodeFromString<CanteenWire>(body) }
        .getOrElse { throw MensaException.Malformed }
        .let { Canteen(id = it.id, name = it.name, city = it.city?.takeIf { c -> c.isNotBlank() }) }

    @Serializable
    private data class DayWire(val date: String, val closed: Boolean)

    @Serializable
    private data class CanteenWire(val id: Int, val name: String, val city: String? = null)

    @Serializable
    private data class MealWire(
        val id: Int,
        val name: String,
        val category: String? = null,
        val notes: List<String>? = null,
        val prices: Map<String, Double?>? = null,
    ) {
        fun toDomain() = Meal(
            id = id,
            name = name,
            category = category ?: "",
            notes = notes ?: emptyList(),
            // null values (and absent keys) → "no price".
            prices = (prices ?: emptyMap()).mapNotNull { (k, v) -> v?.let { k to it } }.toMap(),
        )
    }
}
