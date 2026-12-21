// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.mensa

import java.time.LocalDate

/**
 * One canteen dish from the OpenMensa API.
 *
 * `prices` is deliberately an open map, not a fixed type: each canteen exposes
 * a different, partial set of price keys (`students`, `employees`, `pupils`,
 * `others`) and individual values can be `null`. A `null` or missing key is
 * treated as "no price", never as an error.
 *
 * @property id OpenMensa meal id.
 * @property name Dish name.
 * @property category Serving counter the dish is offered at.
 * @property notes Additional notes such as allergens or additives.
 * @property prices Prices in euros keyed by price group.
 */
data class Meal(
    val id: Int,
    val name: String,
    val category: String,
    val notes: List<String>,
    val prices: Map<String, Double>,
) {
    /** Price for students, or null when not listed. */
    val studentPrice: Double? get() = prices["students"]

    /** Price for employees, or null when not listed. */
    val employeePrice: Double? get() = prices["employees"]

    /**
     * True for a dish of the lunch offering (main courses and the dessert),
     * false for café goods – bread rolls, cake, pastries, snacks.
     *
     * Decided on the serving counter the dish belongs to ([category]), not on
     * its price. Hannover runs its lunch over PASTA & FRIENDS, FLEISCH & MEER,
     * VEGGIE & VEGAN, EVERGREENS, QUERBEET and SÜSSE ECKE, and its café goods
     * over Brötchen, Kuchen und Gebäck, Snacks, Bagels, Laugengebäck and
     * Croissants – the counter says what a thing is, the price only correlates.
     *
     * A blocklist rather than a list of known lunch counters, because the
     * counter names are free text per canteen: an unknown name is a dish we
     * have never seen, and showing one item too many is the lesser mistake
     * against "show every main course". [CAFE_COUNTERS] therefore names only
     * what is unambiguously bakery, snack or beverage.
     */
    val isLunchDish: Boolean
        get() {
            val counter = category.foldedForMatching()
            return CAFE_COUNTERS.none { it in counter }
        }

    private companion object {
        /**
         * Counter-name fragments that mark café goods. Matched as substrings
         * against the folded category, so German compounds are covered
         * (`Laugengebäck` → `laugen`, `gebaeck`).
         *
         * Deliberately without "kuchen": it would also match `Pfannkuchen`.
         * `Kuchen und Gebäck` is caught by `gebaeck` anyway, and a bare cake
         * counter elsewhere is exactly the harmless over-inclusion above.
         */
        val CAFE_COUNTERS = listOf(
            "broetchen", "brotchen", "gebaeck", "geback", "backwaren",
            "snack", "bagel", "croissant", "laugen", "getraenk", "getrank", "kaffee",
        )
    }
}

/** Lowercased with German umlauts spelled out, for accent-blind matching. */
private fun String.foldedForMatching(): String = lowercase()
    .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")

/**
 * Static metadata of an OpenMensa canteen (name, city). Public data, no PII.
 *
 * @property id OpenMensa canteen id.
 * @property name Canteen name.
 * @property city City of the canteen, if known.
 */
data class Canteen(
    val id: Int,
    val name: String,
    val city: String? = null,
)

/**
 * The resolved menu of one canteen on one day. Distinguishes the three
 * non-error display states (open / closed / no-plan).
 *
 * @property canteenId OpenMensa canteen id.
 * @property date Day the menu applies to.
 * @property closed Whether the canteen is closed on [date].
 * @property meals All meals offered, including café goods.
 */
data class MensaDayMenu(
    val canteenId: Int,
    val date: LocalDate,
    val closed: Boolean,
    val meals: List<Meal>,
) {
    /** Display state derived from `closed` + `meals`. */
    sealed interface State {
        /**
         * The canteen serves lunch dishes.
         *
         * @property meals The lunch dishes to show.
         */
        data class Open(val meals: List<Meal>) : State

        /** The canteen is closed that day. */
        data object Closed : State

        /** No lunch plan is published for that day. */
        data object NoPlan : State
    }

    /**
     * The lunch offering: every main course plus the dessert. Café goods (bread
     * rolls, cake, snacks) are dropped – a menu is read to decide what to have
     * for lunch, and the café locations list up to 167 filled rolls a day, which
     * buries any actual dish. A location serving nothing but café goods therefore
     * resolves to [State.NoPlan]: reporting "no menu" is the honest answer to
     * "what is there for lunch", and far more useful than the pastry list.
     */
    val dishes: List<Meal>
        get() = meals.filter { it.isLunchDish }

    /** Display state derived from [closed] and [dishes]. */
    val state: State
        get() = when {
            closed -> State.Closed
            dishes.isNotEmpty() -> State.Open(dishes)
            else -> State.NoPlan
        }
}

/**
 * One day of a canteen's published plan, from `GET /canteens/{id}/days`.
 * A date the list does not contain has no plan.
 *
 * @property date The planned day.
 * @property closed Whether the canteen is closed that day.
 */
data class MensaPlanDay(val date: LocalDate, val closed: Boolean)

/**
 * Errors a [MensaDataProvider] may throw. Closed canteens and empty plans are
 * **not** errors – they are normal [MensaDayMenu.State] values.
 */
sealed class MensaException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /**
     * Whether a previously cached plan may stand in for the failed answer: the
     * network was unreachable, the service failed (5xx) or kept rate-limiting
     * (429), or it answered with something unreadable. Any other client error
     * (4xx) says the request itself is wrong, so an old copy is not shown.
     */
    abstract val allowsStaleFallback: Boolean

    /** Network transport failed (offline, timeout, TLS …). */
    class Transport(cause: Throwable) : MensaException("mensa transport failure", cause) {
        override val allowsStaleFallback: Boolean get() = true
    }

    /**
     * Server returned a non-success status other than "no plan".
     *
     * @property status HTTP status code.
     */
    data class Http(val status: Int) : MensaException("mensa HTTP $status") {
        override val allowsStaleFallback: Boolean
            get() = status == HTTP_TOO_MANY_REQUESTS || status >= HTTP_SERVER_ERROR
    }

    /** Response body was not the expected JSON shape. */
    data object Malformed : MensaException("mensa malformed response") {
        override val allowsStaleFallback: Boolean get() = true
    }

    private companion object {
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val HTTP_SERVER_ERROR = 500
    }
}

/**
 * The OpenMensa transport. Implementations run off the main thread (the UI
 * never blocks a frame on a fetch). "No plan" answers (204, 404) are returned
 * as empty results; only transport, status and decode failures throw
 * [MensaException].
 */
interface MensaDataProvider {
    /**
     * The planned days of [canteenId] from [start] through [end], in one
     * request per result page. Dates outside the range are dropped.
     */
    suspend fun planDays(canteenId: Int, start: LocalDate, end: LocalDate): List<MensaPlanDay>

    /** All meals of [canteenId] on [date]; empty when no plan is published. */
    suspend fun meals(canteenId: Int, date: LocalDate): List<Meal>

    /** Static metadata (name, city) of a canteen, for the location carousel. */
    suspend fun canteen(canteenId: Int): Canteen
}
