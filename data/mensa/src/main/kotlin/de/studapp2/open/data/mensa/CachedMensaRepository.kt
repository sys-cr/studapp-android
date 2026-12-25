// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.mensa

import de.studapp2.open.core.domain.mensa.CachedCanteenName
import de.studapp2.open.core.domain.mensa.CachedMensaDay
import de.studapp2.open.core.domain.mensa.MensaCache
import de.studapp2.open.core.domain.mensa.MensaDataProvider
import de.studapp2.open.core.domain.mensa.MensaDayMenu
import de.studapp2.open.core.domain.mensa.MensaDayResult
import de.studapp2.open.core.domain.mensa.MensaException
import de.studapp2.open.core.domain.mensa.MensaMenus
import de.studapp2.open.core.domain.mensa.MensaPlanDay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Canteen plans from OpenMensa behind an on-device cache.
 *
 * - A day fetched less than [FRESH_FOR_MILLIS] ago is served without a request
 *   (hourly refetch).
 * - Otherwise one `days` request per canteen covers the whole range asked for,
 *   then meals are fetched only for the planned, open days among the outdated
 *   ones – a week costs at most six requests per canteen instead of ten.
 * - When the refresh fails in a way an older copy can bridge (offline, 5xx,
 *   429, unreadable answer – [MensaException.allowsStaleFallback]) the cached
 *   copy is shown, marked with its fetch time. Any other 4xx shows the error.
 * - Days before the current week's Monday and beyond [KEEP_WEEKS] weeks are
 *   pruned after every refresh.
 *
 * @param beforeFetch Runs in the coroutine that will store the answer, so a
 *   sign-out can stop it before it wipes the cache.
 */
class CachedMensaRepository(
    private val client: MensaDataProvider,
    private val cache: MensaCache,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val beforeFetch: suspend () -> Unit = {},
) : MensaMenus {

    override suspend fun menus(
        orgId: String,
        canteenId: Int,
        dates: List<LocalDate>,
    ): Map<LocalDate, MensaDayResult> {
        if (dates.isEmpty()) return emptyMap()
        val now = clock.millis()
        val cached = cache.days(orgId, canteenId, dates).associateBy { it.menu.date }
        val outdated = dates.distinct().filterNot { cached[it]?.isFresh(now, FRESH_FOR_MILLIS) == true }
        val refreshed = if (outdated.isEmpty()) emptyMap() else refresh(canteenId, outdated)

        val fetched = refreshed.values.mapNotNull { (it as? Fetch.Success)?.menu }
        if (fetched.isNotEmpty()) {
            cache.saveDays(orgId, fetched.map { CachedMensaDay(it, now) })
            prune()
        }
        return dates.associateWith { date ->
            when (val fetch = refreshed[date]) {
                null -> MensaDayResult.Loaded(cached.getValue(date).menu)
                is Fetch.Success -> MensaDayResult.Loaded(fetch.menu)
                is Fetch.Failure -> cached[date]
                    ?.takeIf { fetch.error.allowsStaleFallback }
                    ?.let { MensaDayResult.Loaded(it.menu, staleSinceMillis = it.fetchedAtMillis) }
                    ?: MensaDayResult.Failed
            }
        }
    }

    override suspend fun canteenNames(orgId: String, canteenIds: List<Int>): Map<Int, String> {
        val now = clock.millis()
        val cached = cache.canteenNames(orgId, canteenIds)
        val outdated = canteenIds.distinct().filterNot { cached[it]?.isFresh(now) == true }
        if (outdated.isNotEmpty()) beforeFetch()
        val fetched = coroutineScope {
            outdated.map { id -> async { id to fetchName(id) } }.awaitAll()
        }
        fetched.forEach { (id, name) ->
            if (name != null) cache.saveCanteenName(orgId, id, CachedCanteenName(name, now))
        }
        val fresh = fetched.mapNotNull { (id, name) -> name?.let { id to it } }.toMap()
        return canteenIds.mapNotNull { id -> (fresh[id] ?: cached[id]?.name)?.let { id to it } }.toMap()
    }

    private suspend fun fetchName(canteenId: Int): String? = try {
        client.canteen(canteenId).name.takeIf { it.isNotBlank() }
    } catch (ignored: MensaException) {
        null
    }

    /** One `days` request for the range, then the meals of each open day in parallel. */
    private suspend fun refresh(canteenId: Int, dates: List<LocalDate>): Map<LocalDate, Fetch> {
        beforeFetch()
        val plan = try {
            client.planDays(canteenId, dates.min(), dates.max()).associateBy { it.date }
        } catch (e: MensaException) {
            return dates.associateWith { Fetch.Failure(e) }
        }
        return coroutineScope {
            dates.map { date -> async { date to fetchDay(canteenId, date, plan[date]) } }.awaitAll().toMap()
        }
    }

    private suspend fun fetchDay(canteenId: Int, date: LocalDate, planned: MensaPlanDay?): Fetch = when {
        planned == null -> Fetch.Success(MensaDayMenu(canteenId, date, closed = false, meals = emptyList()))
        planned.closed -> Fetch.Success(MensaDayMenu(canteenId, date, closed = true, meals = emptyList()))
        else -> try {
            Fetch.Success(MensaDayMenu(canteenId, date, closed = false, meals = client.meals(canteenId, date)))
        } catch (e: MensaException) {
            Fetch.Failure(e)
        }
    }

    private suspend fun prune() {
        val monday = LocalDate.now(clock).with(DayOfWeek.MONDAY)
        cache.pruneDays(from = monday, until = monday.plusWeeks(KEEP_WEEKS).minusDays(1))
    }

    private sealed interface Fetch {
        data class Success(val menu: MensaDayMenu) : Fetch
        data class Failure(val error: MensaException) : Fetch
    }

    companion object {
        /** How long a fetched day is served without asking OpenMensa again (hourly refetch). */
        const val FRESH_FOR_MILLIS = 60 * 60 * 1_000L

        /** How long a canteen name is served without asking again. */
        const val NAME_FRESH_FOR_MILLIS = 7 * 24 * 60 * 60 * 1_000L

        /** Weeks kept per canteen, from the current week's Monday. */
        const val KEEP_WEEKS = 3L
    }
}

/** Fetched less than [maxAgeMillis] ago, and not in the future (a clock set back). */
private fun CachedMensaDay.isFresh(now: Long, maxAgeMillis: Long): Boolean =
    fetchedAtMillis <= now && now - fetchedAtMillis < maxAgeMillis

private fun CachedCanteenName.isFresh(now: Long): Boolean =
    fetchedAtMillis <= now && now - fetchedAtMillis < CachedMensaRepository.NAME_FRESH_FOR_MILLIS
