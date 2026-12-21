// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.mensa

import java.time.LocalDate

/**
 * A canteen day as it was last fetched.
 *
 * @property menu The resolved day (open with meals, closed, or no plan).
 * @property fetchedAtMillis When it was fetched, epoch milliseconds.
 */
data class CachedMensaDay(val menu: MensaDayMenu, val fetchedAtMillis: Long)

/**
 * A canteen name as it was last fetched.
 *
 * @property name Canteen name.
 * @property fetchedAtMillis When it was fetched, epoch milliseconds.
 */
data class CachedCanteenName(val name: String, val fetchedAtMillis: Long)

/**
 * On-device store of fetched canteen plans and names, keyed by site, canteen
 * and date. Public data, but it names the user's university, so it lives with
 * the account data and goes with the sign-out wipe.
 */
interface MensaCache {
    /** The stored days of [canteenId] among [dates]; a date never fetched is absent. */
    suspend fun days(orgId: String, canteenId: Int, dates: Collection<LocalDate>): List<CachedMensaDay>

    /** Stores [days] for [orgId], replacing earlier copies of the same canteen and date. */
    suspend fun saveDays(orgId: String, days: List<CachedMensaDay>)

    /** The stored names of [canteenIds]; a canteen never fetched is absent. */
    suspend fun canteenNames(orgId: String, canteenIds: Collection<Int>): Map<Int, CachedCanteenName>

    /** Stores the name of [canteenId] for [orgId]. */
    suspend fun saveCanteenName(orgId: String, canteenId: Int, name: CachedCanteenName)

    /** Drops every stored day before [from] or after [until]. */
    suspend fun pruneDays(from: LocalDate, until: LocalDate)
}

/** One canteen day for the UI: the plan, or the failure to get one. */
sealed interface MensaDayResult {
    /**
     * A plan to show.
     *
     * @property menu The day.
     * @property staleSinceMillis Null when current; otherwise the fetch time of
     *   the older copy shown because the refresh failed.
     */
    data class Loaded(val menu: MensaDayMenu, val staleSinceMillis: Long? = null) : MensaDayResult

    /** Neither a current answer nor an acceptable older copy. */
    data object Failed : MensaDayResult
}

/** Canteen plans and names for the mensa tile, served from the cache where it is fresh enough. */
interface MensaMenus {
    /** One result per date in [dates] for [canteenId] of site [orgId]. */
    suspend fun menus(orgId: String, canteenId: Int, dates: List<LocalDate>): Map<LocalDate, MensaDayResult>

    /** The names of [canteenIds] that are known; an unknown one is absent. */
    suspend fun canteenNames(orgId: String, canteenIds: List<Int>): Map<Int, String>
}
