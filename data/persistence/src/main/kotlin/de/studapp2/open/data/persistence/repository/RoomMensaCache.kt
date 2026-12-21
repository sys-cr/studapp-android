// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.mensa.CachedCanteenName
import de.studapp2.open.core.domain.mensa.CachedMensaDay
import de.studapp2.open.core.domain.mensa.Meal
import de.studapp2.open.core.domain.mensa.MensaCache
import de.studapp2.open.core.domain.mensa.MensaDayMenu
import de.studapp2.open.data.persistence.dao.MensaDao
import de.studapp2.open.data.persistence.entity.MensaCanteenEntity
import de.studapp2.open.data.persistence.entity.MensaDayEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * [MensaCache] in the account database (tables `mensa_days`, `mensa_canteens`),
 * so the sign-out wipe of the database takes it along. A row whose meals no
 * longer decode counts as never fetched.
 */
class RoomMensaCache(private val dao: MensaDao) : MensaCache {

    override suspend fun days(orgId: String, canteenId: Int, dates: Collection<LocalDate>): List<CachedMensaDay> =
        dao.days(orgId, canteenId, dates.map(LocalDate::toString)).mapNotNull { it.toDomain() }

    override suspend fun saveDays(orgId: String, days: List<CachedMensaDay>) {
        if (days.isEmpty()) return
        dao.upsertDays(
            days.map { day ->
                MensaDayEntity(
                    orgId = orgId,
                    canteenId = day.menu.canteenId,
                    date = day.menu.date.toString(),
                    closed = day.menu.closed,
                    mealsJson = json.encodeToString(MEALS, day.menu.meals.map(StoredMeal::of)),
                    fetchedAt = day.fetchedAtMillis,
                )
            },
        )
    }

    override suspend fun canteenNames(orgId: String, canteenIds: Collection<Int>): Map<Int, CachedCanteenName> =
        dao.canteens(orgId, canteenIds.toList()).associate { it.canteenId to CachedCanteenName(it.name, it.fetchedAt) }

    override suspend fun saveCanteenName(orgId: String, canteenId: Int, name: CachedCanteenName) {
        dao.upsertCanteen(MensaCanteenEntity(orgId, canteenId, name.name, name.fetchedAtMillis))
    }

    override suspend fun pruneDays(from: LocalDate, until: LocalDate) {
        dao.pruneDays(from.toString(), until.toString())
    }

    private fun MensaDayEntity.toDomain(): CachedMensaDay? = runCatching {
        val meals = json.decodeFromString(MEALS, mealsJson).map(StoredMeal::toDomain)
        CachedMensaDay(MensaDayMenu(canteenId, LocalDate.parse(date), closed, meals), fetchedAt)
    }.getOrNull()

    /** The stored form of a [Meal]; decoupled from the domain type so it can evolve. */
    @Serializable
    private data class StoredMeal(
        val id: Int,
        val name: String,
        val category: String = "",
        val notes: List<String> = emptyList(),
        val prices: Map<String, Double> = emptyMap(),
    ) {
        fun toDomain() = Meal(id = id, name = name, category = category, notes = notes, prices = prices)

        companion object {
            fun of(meal: Meal) = StoredMeal(meal.id, meal.name, meal.category, meal.notes, meal.prices)
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val MEALS = ListSerializer(StoredMeal.serializer())
    }
}
