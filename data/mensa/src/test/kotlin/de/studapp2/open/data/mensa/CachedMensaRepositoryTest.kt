// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.mensa

import de.studapp2.open.core.domain.mensa.CachedCanteenName
import de.studapp2.open.core.domain.mensa.CachedMensaDay
import de.studapp2.open.core.domain.mensa.Canteen
import de.studapp2.open.core.domain.mensa.Meal
import de.studapp2.open.core.domain.mensa.MensaCache
import de.studapp2.open.core.domain.mensa.MensaDataProvider
import de.studapp2.open.core.domain.mensa.MensaDayMenu
import de.studapp2.open.core.domain.mensa.MensaDayResult
import de.studapp2.open.core.domain.mensa.MensaException
import de.studapp2.open.core.domain.mensa.MensaPlanDay
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class CachedMensaRepositoryTest {

    // 2026-09-30 is a Wednesday; its week starts on 2026-09-28.
    private val monday = LocalDate.of(2026, 9, 28)
    private val wednesday = monday.plusDays(2)
    private val week = (0L..4L).map { monday.plusDays(it) }
    private val curry = Meal(1, "Curry", "VEGAN", listOf("vegan"), mapOf("students" to 2.1))

    private var nowMillis = wednesday.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = Instant.ofEpochMilli(nowMillis)
    }

    private val cache = FakeCache()
    private val client = FakeClient()
    private val repository = CachedMensaRepository(client, cache, clock)

    // MARK: sign-out

    @Test
    fun `a sign-out can stop a fetch before its answer is stored`() = runTest {
        client.plan = listOf(MensaPlanDay(wednesday, closed = true))
        var stopped = 0
        val repository = CachedMensaRepository(client, cache, clock, beforeFetch = {
            stopped++
            throw CancellationException("signed out")
        })

        assertTrue(runCatching { repository.menus(ORG, 7, week) }.isFailure)
        assertTrue(runCatching { repository.canteenNames(ORG, listOf(7)) }.isFailure)

        assertEquals(2, stopped)
        assertTrue(client.planCalls.isEmpty())
        assertTrue(cache.days(ORG, 7, week).isEmpty())
    }

    // MARK: fewer requests

    @Test
    fun `a week costs one days request and meals only for open days`() = runTest {
        client.plan = listOf(
            MensaPlanDay(monday, closed = false),
            MensaPlanDay(monday.plusDays(1), closed = true),
            MensaPlanDay(wednesday, closed = false),
            // Thursday is missing from the list: no plan.
            MensaPlanDay(monday.plusDays(4), closed = false),
        )
        client.meals = { date -> if (date == monday.plusDays(4)) emptyList() else listOf(curry) }

        val result = repository.menus(ORG, 7, week)

        assertEquals(listOf(Triple(7, monday, monday.plusDays(4))), client.planCalls)
        assertEquals(setOf(monday, wednesday, monday.plusDays(4)), client.mealCalls.map { it.second }.toSet())
        assertEquals(MensaDayMenu.State.Open(listOf(curry)), result.menu(monday).state)
        assertEquals(MensaDayMenu.State.Closed, result.menu(monday.plusDays(1)).state)
        assertEquals(MensaDayMenu.State.NoPlan, result.menu(monday.plusDays(3)).state)
        assertEquals(MensaDayMenu.State.NoPlan, result.menu(monday.plusDays(4)).state)
        assertTrue(result.values.all { (it as MensaDayResult.Loaded).staleSinceMillis == null })
    }

    @Test
    fun `a week through the real client costs one days request plus the open days`() = runTest {
        val paths = mutableListOf<String>()
        val engine = MockEngine { request ->
            paths += request.url.encodedPath
            val body = if (request.url.encodedPath.endsWith("/days")) {
                week.joinToString(",", "[", "]") { """{"date":"$it","closed":${it == monday.plusDays(1)}}""" }
            } else {
                """[{"id":1,"name":"Curry","category":"VEGAN"}]"""
            }
            val type = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            respond(body, HttpStatusCode.OK, type)
        }
        val real = OpenMensaClient(
            httpClient = HttpClient(engine),
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

        CachedMensaRepository(real, cache, clock).menus(ORG, 7, week)

        // One days list and four meals instead of five day requests plus five meals.
        assertEquals(1, paths.count { it.endsWith("/days") })
        assertEquals(4, paths.count { it.endsWith("/meals") })
        assertEquals(5, paths.size)
    }

    // MARK: freshness

    @Test
    fun `a day fetched within the hour is served without a request`() = runTest {
        client.plan = listOf(MensaPlanDay(wednesday, closed = false))
        repository.menus(ORG, 7, listOf(wednesday))
        nowMillis += CachedMensaRepository.FRESH_FOR_MILLIS - 1

        val again = repository.menus(ORG, 7, listOf(wednesday))

        assertEquals(1, client.planCalls.size)
        assertEquals(1, client.mealCalls.size)
        assertEquals(MensaDayMenu.State.Open(listOf(curry)), again.menu(wednesday).state)
    }

    @Test
    fun `an older day is fetched again`() = runTest {
        client.plan = listOf(MensaPlanDay(wednesday, closed = false))
        repository.menus(ORG, 7, listOf(wednesday))
        nowMillis += CachedMensaRepository.FRESH_FOR_MILLIS
        client.plan = listOf(MensaPlanDay(wednesday, closed = true))

        val again = repository.menus(ORG, 7, listOf(wednesday))

        assertEquals(2, client.planCalls.size)
        assertEquals(MensaDayMenu.State.Closed, again.menu(wednesday).state)
        assertEquals(nowMillis, cache.stored(wednesday)?.fetchedAtMillis)
    }

    @Test
    fun `only the outdated days of a range are refetched`() = runTest {
        client.plan = listOf(MensaPlanDay(wednesday, closed = false))
        repository.menus(ORG, 7, listOf(wednesday))

        repository.menus(ORG, 7, week)

        assertEquals(Triple(7, monday, monday.plusDays(4)), client.planCalls.last())
        assertEquals(1, client.mealCalls.count { it.second == wednesday })
    }

    @Test
    fun `a fetch time in the future counts as outdated`() = runTest {
        cache.saveDays(ORG, listOf(CachedMensaDay(MensaDayMenu(7, wednesday, true, emptyList()), nowMillis + 60_000)))

        repository.menus(ORG, 7, listOf(wednesday))

        assertEquals(1, client.planCalls.size)
    }

    // MARK: offline fallback

    @Test
    fun `connectivity failure serves the older copy marked stale`() = runTest {
        assertStaleServedOn(MensaException.Transport(java.io.IOException("offline")))
    }

    @Test
    fun `server error serves the older copy marked stale`() = runTest {
        assertStaleServedOn(MensaException.Http(503))
    }

    @Test
    fun `unreadable answer serves the older copy marked stale`() = runTest {
        assertStaleServedOn(MensaException.Malformed)
    }

    @Test
    fun `rate limit after the retries serves the older copy marked stale`() = runTest {
        assertStaleServedOn(MensaException.Http(429))
    }

    private suspend fun assertStaleServedOn(error: MensaException) {
        val fetchedAt = nowMillis - 3 * CachedMensaRepository.FRESH_FOR_MILLIS
        cache.saveDays(ORG, listOf(CachedMensaDay(MensaDayMenu(7, wednesday, false, listOf(curry)), fetchedAt)))
        client.planError = error

        val result = repository.menus(ORG, 7, listOf(wednesday, monday.plusDays(3)))

        val expected = MensaDayResult.Loaded(MensaDayMenu(7, wednesday, false, listOf(curry)), fetchedAt)
        assertEquals(expected, result[wednesday])
        // Nothing older to show for Thursday.
        assertEquals(MensaDayResult.Failed, result[monday.plusDays(3)])
        // The stale copy keeps its own fetch time.
        assertEquals(fetchedAt, cache.stored(wednesday)?.fetchedAtMillis)
    }

    @Test
    fun `a client error shows no older copy`() = runTest {
        cache.saveDays(ORG, listOf(CachedMensaDay(MensaDayMenu(7, wednesday, false, listOf(curry)), 1L)))
        client.planError = MensaException.Http(403)

        assertEquals(MensaDayResult.Failed, repository.menus(ORG, 7, listOf(wednesday))[wednesday])
    }

    @Test
    fun `a failed meals request falls back for that day only`() = runTest {
        val fetchedAt = nowMillis - 2 * CachedMensaRepository.FRESH_FOR_MILLIS
        cache.saveDays(ORG, listOf(CachedMensaDay(MensaDayMenu(7, wednesday, false, listOf(curry)), fetchedAt)))
        client.plan = listOf(MensaPlanDay(monday, closed = false), MensaPlanDay(wednesday, closed = false))
        client.meals = { date -> if (date == wednesday) throw MensaException.Http(502) else listOf(curry) }

        val result = repository.menus(ORG, 7, listOf(monday, wednesday))

        assertEquals(MensaDayResult.Loaded(MensaDayMenu(7, monday, false, listOf(curry))), result[monday])
        assertEquals(fetchedAt, (result[wednesday] as MensaDayResult.Loaded).staleSinceMillis)
    }

    // MARK: pruning

    @Test
    fun `a refresh prunes to three weeks from the current monday`() = runTest {
        client.plan = listOf(MensaPlanDay(wednesday, closed = true))

        repository.menus(ORG, 7, listOf(wednesday))

        assertEquals(monday to monday.plusDays(20), cache.pruned.single())
    }

    @Test
    fun `nothing fetched prunes nothing`() = runTest {
        client.planError = MensaException.Transport(java.io.IOException("offline"))

        repository.menus(ORG, 7, listOf(wednesday))

        assertTrue(cache.pruned.isEmpty())
        assertTrue(repository.menus(ORG, 7, emptyList()).isEmpty())
    }

    // MARK: names

    @Test
    fun `names are fetched once and then read from the cache`() = runTest {
        assertEquals(mapOf(7 to "Mensa 7", 8 to "Mensa 8"), repository.canteenNames(ORG, listOf(7, 8)))
        assertEquals(mapOf(7 to "Mensa 7", 8 to "Mensa 8"), repository.canteenNames(ORG, listOf(7, 8)))

        assertEquals(listOf(7, 8), client.canteenCalls.sorted())
    }

    @Test
    fun `an outdated name survives a failed refresh`() = runTest {
        cache.saveCanteenName(ORG, 7, CachedCanteenName("Alte Mensa", 0L))
        client.canteenError = MensaException.Transport(java.io.IOException("offline"))

        assertEquals(mapOf(7 to "Alte Mensa"), repository.canteenNames(ORG, listOf(7, 8)))
    }

    private fun Map<LocalDate, MensaDayResult>.menu(date: LocalDate) = (getValue(date) as MensaDayResult.Loaded).menu

    private inner class FakeClient : MensaDataProvider {
        var plan: List<MensaPlanDay> = emptyList()
        var planError: MensaException? = null
        var meals: (LocalDate) -> List<Meal> = { listOf(curry) }
        var canteenError: MensaException? = null
        val planCalls = mutableListOf<Triple<Int, LocalDate, LocalDate>>()
        val mealCalls = mutableListOf<Pair<Int, LocalDate>>()
        val canteenCalls = mutableListOf<Int>()

        override suspend fun planDays(canteenId: Int, start: LocalDate, end: LocalDate): List<MensaPlanDay> {
            planCalls += Triple(canteenId, start, end)
            planError?.let { throw it }
            return plan.filter { it.date in start..end }
        }

        override suspend fun meals(canteenId: Int, date: LocalDate): List<Meal> {
            mealCalls += canteenId to date
            return meals(date)
        }

        override suspend fun canteen(canteenId: Int): Canteen {
            canteenCalls += canteenId
            canteenError?.let { throw it }
            return Canteen(canteenId, "Mensa $canteenId")
        }
    }

    private class FakeCache : MensaCache {
        private val days = mutableMapOf<Triple<String, Int, LocalDate>, CachedMensaDay>()
        private val names = mutableMapOf<Pair<String, Int>, CachedCanteenName>()
        val pruned = mutableListOf<Pair<LocalDate, LocalDate>>()

        fun stored(date: LocalDate) = days[Triple(ORG, 7, date)]

        override suspend fun days(orgId: String, canteenId: Int, dates: Collection<LocalDate>) =
            dates.mapNotNull { days[Triple(orgId, canteenId, it)] }

        override suspend fun saveDays(orgId: String, days: List<CachedMensaDay>) {
            days.forEach { this.days[Triple(orgId, it.menu.canteenId, it.menu.date)] = it }
        }

        override suspend fun canteenNames(orgId: String, canteenIds: Collection<Int>) =
            canteenIds.mapNotNull { id -> names[orgId to id]?.let { id to it } }.toMap()

        override suspend fun saveCanteenName(orgId: String, canteenId: Int, name: CachedCanteenName) {
            names[orgId to canteenId] = name
        }

        override suspend fun pruneDays(from: LocalDate, until: LocalDate) {
            pruned += from to until
            days.keys.removeAll { it.third < from || it.third > until }
        }
    }

    private companion object {
        const val ORG = "studip.example.org"
    }
}
