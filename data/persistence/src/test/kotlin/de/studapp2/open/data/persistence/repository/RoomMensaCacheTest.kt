// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import androidx.room.Room
import de.studapp2.open.core.domain.mensa.CachedCanteenName
import de.studapp2.open.core.domain.mensa.CachedMensaDay
import de.studapp2.open.core.domain.mensa.Meal
import de.studapp2.open.core.domain.mensa.MensaDayMenu
import de.studapp2.open.data.persistence.AppDatabase
import de.studapp2.open.data.persistence.clearAllTablesOffMain
import de.studapp2.open.data.persistence.entity.MensaDayEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.LocalDate

/** The canteen cache on a real SQLite: round trip, separation by site, pruning and the wipe. */
@RunWith(RobolectricTestRunner::class)
class RoomMensaCacheTest {

    private lateinit var db: AppDatabase
    private lateinit var cache: RoomMensaCache

    private val monday = LocalDate.of(2026, 9, 28)
    private val curry = Meal(1, "Curry", "VEGAN", listOf("vegan"), mapOf("students" to 2.1, "employees" to 3.5))

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        cache = RoomMensaCache(db.mensaDao())
    }

    @After
    fun tearDown() = db.close()

    private fun day(date: LocalDate, closed: Boolean = false, meals: List<Meal> = emptyList(), at: Long = 10L) =
        CachedMensaDay(MensaDayMenu(7, date, closed, meals), at)

    @Test
    fun daysRoundTripWithMealsAndStates() = runBlocking {
        val open = day(monday, meals = listOf(curry))
        val closed = day(monday.plusDays(1), closed = true)
        val noPlan = day(monday.plusDays(2))
        cache.saveDays(ORG, listOf(open, closed, noPlan))

        val read = cache.days(ORG, 7, listOf(monday, monday.plusDays(1), monday.plusDays(2), monday.plusDays(3)))

        assertEquals(setOf(open, closed, noPlan), read.toSet())
    }

    @Test
    fun aNewerFetchReplacesTheOlderCopy() = runBlocking {
        cache.saveDays(ORG, listOf(day(monday, at = 1L)))
        cache.saveDays(ORG, listOf(day(monday, meals = listOf(curry), at = 2L)))

        assertEquals(listOf(day(monday, meals = listOf(curry), at = 2L)), cache.days(ORG, 7, listOf(monday)))
    }

    @Test
    fun sitesAndCanteensAreKeptApart() = runBlocking {
        cache.saveDays(ORG, listOf(day(monday)))

        assertTrue(cache.days("other.example.org", 7, listOf(monday)).isEmpty())
        assertTrue(cache.days(ORG, 8, listOf(monday)).isEmpty())
    }

    @Test
    fun pruningDropsDaysOutsideTheKeptRange() = runBlocking {
        val dates = listOf(monday.minusDays(1), monday, monday.plusDays(20), monday.plusDays(21))
        cache.saveDays(ORG, dates.map { day(it) })

        cache.pruneDays(from = monday, until = monday.plusDays(20))

        assertEquals(setOf(monday, monday.plusDays(20)), cache.days(ORG, 7, dates).map { it.menu.date }.toSet())
    }

    @Test
    fun anUnreadableRowCountsAsNeverFetched() = runBlocking {
        db.mensaDao().upsertDays(listOf(MensaDayEntity(ORG, 7, monday.toString(), false, "{broken", 1L)))

        assertTrue(cache.days(ORG, 7, listOf(monday)).isEmpty())
    }

    @Test
    fun canteenNamesRoundTripPerSite() = runBlocking {
        cache.saveCanteenName(ORG, 7, CachedCanteenName("Hauptmensa", 5L))

        assertEquals(mapOf(7 to CachedCanteenName("Hauptmensa", 5L)), cache.canteenNames(ORG, listOf(7, 8)))
        assertTrue(cache.canteenNames("other.example.org", listOf(7)).isEmpty())
    }

    @Test
    fun theSignOutWipeEmptiesTheCache() = runBlocking {
        cache.saveDays(ORG, listOf(day(monday, meals = listOf(curry))))
        cache.saveCanteenName(ORG, 7, CachedCanteenName("Hauptmensa", 5L))

        db.clearAllTablesOffMain()

        assertTrue(cache.days(ORG, 7, listOf(monday)).isEmpty())
        assertTrue(cache.canteenNames(ORG, listOf(7)).isEmpty())
    }

    private companion object {
        const val ORG = "studip.example.org"
    }
}
