// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.mensa.Meal
import de.studapp2.open.core.domain.mensa.MensaDayMenu
import de.studapp2.open.core.domain.mensa.MensaDayResult
import de.studapp2.open.core.domain.mensa.MensaMenus
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate

/** Presentational state of one canteen day. */
internal sealed interface MensaDayUi {
    data object Loading : MensaDayUi
    data class Menu(val meals: List<Meal>) : MensaDayUi
    data object Closed : MensaDayUi
    data object NoPlan : MensaDayUi
    data object Error : MensaDayUi
}

/** Cache key: one canteen on one calendar day. */
internal data class MensaDayKey(val canteenId: Int, val date: LocalDate)

/**
 * The week shown in the week sheet: the current week or the one after it.
 * [days] are Monday to Friday, [selectedDay] is one of them.
 */
internal data class MensaWeekUi(val isNextWeek: Boolean, val days: List<LocalDate>, val selectedDay: LocalDate) {
    val canShowPrevious: Boolean get() = isNextWeek
    val canShowNext: Boolean get() = !isNextWeek

    companion object {
        /** Initial week for [today]: the current one, or the next one on a weekend. */
        fun start(today: LocalDate): MensaWeekUi = of(today, nextWeek = today.isWeekend())

        /**
         * The current or the next week relative to [today]. Selects today when it
         * lies in that week on a weekday, otherwise the week's Monday.
         */
        fun of(today: LocalDate, nextWeek: Boolean): MensaWeekUi {
            val monday = today.with(DayOfWeek.MONDAY).plusWeeks(if (nextWeek) 1 else 0)
            val days = (0L..4L).map { monday.plusDays(it) }
            return MensaWeekUi(nextWeek, days, if (today in days) today else monday)
        }

        private fun LocalDate.isWeekend() = dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY
    }
}

/**
 * Loads canteen names and day menus for the mensa widget and its week sheet.
 *
 * [MensaMenus] keeps the plans on the device and asks OpenMensa at most hourly;
 * this view model mirrors what it answered per canteen and day, so switching
 * tabs or rotating the device does not even read the cache again. An entry is
 * asked for again when it failed, when it is an older copy shown for a failed
 * refresh, or after [RELOAD_AFTER_MILLIS]. A different site starts empty.
 */
internal class MensaViewModel(
    private val menus: MensaMenus,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    private val namesState = MutableStateFlow<Map<Int, String>>(emptyMap())
    val names: StateFlow<Map<Int, String>> = namesState.asStateFlow()

    private val menusState = MutableStateFlow<Map<MensaDayKey, MensaDayUi>>(emptyMap())
    val dayMenus: StateFlow<Map<MensaDayKey, MensaDayUi>> = menusState.asStateFlow()

    private val staleState = MutableStateFlow<Map<MensaDayKey, Long>>(emptyMap())

    /** Days shown from an older copy because the refresh failed: key to its fetch time (epoch ms). */
    val staleSince: StateFlow<Map<MensaDayKey, Long>> = staleState.asStateFlow()

    private val inFlight = mutableSetOf<MensaDayKey>()
    private val loadedAt = mutableMapOf<MensaDayKey, Long>()
    private var orgId: String? = null

    private val weekState = MutableStateFlow(MensaWeekUi.start(today()))

    /** Week shown in the week sheet; reset by [startWeek] whenever the sheet opens. */
    val week: StateFlow<MensaWeekUi> = weekState.asStateFlow()

    /** Today according to the injected clock. */
    fun today(): LocalDate = LocalDate.now(clock)

    /** Today, and each new day as it begins. */
    fun days(): Flow<LocalDate> = flow {
        while (true) {
            val day = today()
            emit(day)
            val midnight = day.plusDays(1).atStartOfDay(clock.zone).toInstant().toEpochMilli()
            delay((midnight - clock.millis()).coerceAtLeast(MIN_DAY_CHECK_MILLIS))
        }
    }.distinctUntilChanged()

    /** Starts on the current week, or on the next one when opened on a weekend. */
    fun startWeek() {
        weekState.value = MensaWeekUi.start(today())
    }

    /** Switches between the current week (`false`) and the next one (`true`). */
    fun showWeek(nextWeek: Boolean) {
        if (weekState.value.isNextWeek != nextWeek) weekState.value = MensaWeekUi.of(today(), nextWeek)
    }

    /** Selects [day] when it belongs to the shown week. */
    fun selectDay(day: LocalDate) {
        weekState.update { if (day in it.days) it.copy(selectedDay = day) else it }
    }

    /** Names of [canteenIds] of site [org]; already known names are not requested again. */
    fun loadNames(org: String, canteenIds: List<Int>) {
        switchTo(org)
        val missing = canteenIds.filter { namesState.value[it].isNullOrBlank() }
        if (missing.isEmpty()) return
        viewModelScope.launch {
            val fetched = suspendCatching { menus.canteenNames(org, missing) }.getOrDefault(emptyMap())
            if (org == orgId) namesState.update { it + fetched }
        }
    }

    /** Menus for every pair of [canteenIds] and [dates] of site [org] that needs loading. */
    fun loadMenus(org: String, canteenIds: List<Int>, dates: List<LocalDate>) {
        switchTo(org)
        val now = clock.millis()
        val keys = canteenIds.flatMap { id -> dates.map { MensaDayKey(id, it) } }.filter { needsLoad(it, now) }
        if (keys.isEmpty()) return
        inFlight += keys
        keys.groupBy { it.canteenId }.forEach { (canteenId, canteenKeys) ->
            viewModelScope.launch {
                val days = canteenKeys.map { it.date }
                val results = suspendCatching { menus.menus(org, canteenId, days) }.getOrDefault(emptyMap())
                inFlight -= canteenKeys.toSet()
                if (org != orgId) return@launch
                val loaded = clock.millis()
                canteenKeys.forEach { loadedAt[it] = loaded }
                menusState.update { current -> current + canteenKeys.associateWith { results[it.date].toUi() } }
                staleState.update { current ->
                    current - canteenKeys.toSet() + canteenKeys.mapNotNull { key ->
                        (results[key.date] as? MensaDayResult.Loaded)?.staleSinceMillis?.let { key to it }
                    }
                }
            }
        }
    }

    private fun switchTo(org: String) {
        if (org == orgId) return
        orgId = org
        namesState.value = emptyMap()
        menusState.value = emptyMap()
        staleState.value = emptyMap()
        loadedAt.clear()
        inFlight.clear()
    }

    private fun needsLoad(key: MensaDayKey, now: Long): Boolean {
        if (key in inFlight) return false
        val cached = menusState.value[key] ?: return true
        val age = now - (loadedAt[key] ?: return true)
        return cached == MensaDayUi.Error || key in staleState.value || age !in 0 until RELOAD_AFTER_MILLIS
    }

    private companion object {
        /** Matches the cache's freshness: an older entry is asked for again (hourly). */
        const val RELOAD_AFTER_MILLIS = 60 * 60 * 1_000L

        /** Shortest wait before asking for the date again, should the timer fire early. */
        const val MIN_DAY_CHECK_MILLIS = 1_000L
    }
}

private fun MensaDayResult?.toUi(): MensaDayUi = when (this) {
    is MensaDayResult.Loaded -> when (val s = menu.state) {
        is MensaDayMenu.State.Open -> MensaDayUi.Menu(s.meals)
        MensaDayMenu.State.Closed -> MensaDayUi.Closed
        MensaDayMenu.State.NoPlan -> MensaDayUi.NoPlan
    }
    MensaDayResult.Failed, null -> MensaDayUi.Error
}
