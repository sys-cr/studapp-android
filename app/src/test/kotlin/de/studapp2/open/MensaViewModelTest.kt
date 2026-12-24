// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.mensa.MensaDayMenu
import de.studapp2.open.core.domain.mensa.MensaDayResult
import de.studapp2.open.core.domain.mensa.MensaMenus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class MensaViewModelTest {

    @BeforeEach
    fun setup() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterEach
    fun teardown() = Dispatchers.resetMain()

    private val menus = mockk<MensaMenus>(relaxed = true)
    private var nowMillis = 0L

    private fun vmOn(date: LocalDate): MensaViewModel {
        nowMillis = date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val clock = object : Clock() {
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId?): Clock = this
            override fun instant(): Instant = Instant.ofEpochMilli(nowMillis)
        }
        return MensaViewModel(menus, clock)
    }

    private fun answerClosed(staleSince: Long? = null) {
        coEvery { menus.menus(any(), any(), any()) } answers {
            thirdArg<List<LocalDate>>().associateWith {
                MensaDayResult.Loaded(MensaDayMenu(secondArg(), it, closed = true, meals = emptyList()), staleSince)
            }
        }
    }

    // 2026-09-16 is a Wednesday.
    private val wednesday = LocalDate.of(2026, 9, 16)
    private val monday = LocalDate.of(2026, 9, 14)
    private val nextMonday = LocalDate.of(2026, 9, 21)

    @Test
    fun `the day changes at midnight`() = runTest {
        val vm = vmOn(wednesday)
        val seen = mutableListOf<LocalDate>()
        val noon = nowMillis
        val job = launch { vm.days().collect { seen += it } }
        advanceTimeBy(HALF_DAY_MILLIS - 1)
        assertEquals(listOf(wednesday), seen)

        nowMillis = noon + HALF_DAY_MILLIS
        advanceTimeBy(2)
        assertEquals(listOf(wednesday, wednesday.plusDays(1)), seen)
        job.cancel()
    }

    @Test
    fun `weekday opens the current week on today`() {
        val vm = vmOn(wednesday)
        vm.startWeek()
        val week = vm.week.value
        assertFalse(week.isNextWeek)
        assertEquals((0L..4L).map { monday.plusDays(it) }, week.days)
        assertEquals(wednesday, week.selectedDay)
        assertFalse(week.canShowPrevious)
        assertTrue(week.canShowNext)
    }

    @Test
    fun `saturday and sunday open the next week on its monday`() {
        listOf(LocalDate.of(2026, 9, 19), LocalDate.of(2026, 9, 20)).forEach { day ->
            val vm = vmOn(day)
            vm.startWeek()
            val week = vm.week.value
            assertTrue(week.isNextWeek)
            assertEquals(nextMonday, week.days.first())
            assertEquals(nextMonday, week.selectedDay)
            assertTrue(week.canShowPrevious)
            assertFalse(week.canShowNext)
        }
    }

    @Test
    fun `paging forward selects monday and back returns to today`() {
        val vm = vmOn(wednesday)
        vm.startWeek()
        vm.showWeek(nextWeek = true)
        assertEquals(nextMonday, vm.week.value.selectedDay)
        assertEquals(nextMonday.plusDays(4), vm.week.value.days.last())
        vm.showWeek(nextWeek = false)
        assertEquals(wednesday, vm.week.value.selectedDay)
    }

    @Test
    fun `back to the current week on a weekend selects its monday`() {
        val vm = vmOn(LocalDate.of(2026, 9, 19))
        vm.startWeek()
        vm.showWeek(nextWeek = false)
        assertFalse(vm.week.value.isNextWeek)
        assertEquals(monday, vm.week.value.selectedDay)
    }

    @Test
    fun `selecting a day outside the shown week is ignored`() {
        val vm = vmOn(wednesday)
        vm.startWeek()
        vm.selectDay(monday.plusDays(1))
        assertEquals(monday.plusDays(1), vm.week.value.selectedDay)
        vm.selectDay(nextMonday)
        assertEquals(monday.plusDays(1), vm.week.value.selectedDay)
    }

    @Test
    fun `the other week is loaded once and then served from memory`() = runTest {
        answerClosed()
        val vm = vmOn(wednesday)
        vm.startWeek()
        vm.showWeek(nextWeek = true)
        vm.loadMenus(ORG, listOf(7), vm.week.value.days)
        advanceUntilIdle()
        vm.loadMenus(ORG, listOf(7), vm.week.value.days)
        advanceUntilIdle()
        coVerify(exactly = 1) { menus.menus(ORG, 7, vm.week.value.days) }
        vm.week.value.days.forEach { day ->
            assertEquals(MensaDayUi.Closed, vm.dayMenus.value[MensaDayKey(7, day)])
        }
        assertTrue(vm.staleSince.value.isEmpty())
    }

    @Test
    fun `each canteen is asked once for all its days`() = runTest {
        answerClosed()
        val vm = vmOn(wednesday)
        vm.loadMenus(ORG, listOf(7, 8), listOf(monday, wednesday))
        advanceUntilIdle()
        coVerify(exactly = 1) { menus.menus(ORG, 7, listOf(monday, wednesday)) }
        coVerify(exactly = 1) { menus.menus(ORG, 8, listOf(monday, wednesday)) }
    }

    @Test
    fun `an entry is asked for again after an hour`() = runTest {
        answerClosed()
        val vm = vmOn(wednesday)
        vm.loadMenus(ORG, listOf(7), listOf(wednesday))
        advanceUntilIdle()
        nowMillis += 60 * 60 * 1_000L
        vm.loadMenus(ORG, listOf(7), listOf(wednesday))
        advanceUntilIdle()
        coVerify(exactly = 2) { menus.menus(ORG, 7, listOf(wednesday)) }
    }

    @Test
    fun `an older copy is marked stale and asked for again`() = runTest {
        answerClosed(staleSince = 42L)
        val vm = vmOn(wednesday)
        vm.loadMenus(ORG, listOf(7), listOf(wednesday))
        advanceUntilIdle()
        assertEquals(mapOf(MensaDayKey(7, wednesday) to 42L), vm.staleSince.value)

        answerClosed()
        vm.loadMenus(ORG, listOf(7), listOf(wednesday))
        advanceUntilIdle()
        assertTrue(vm.staleSince.value.isEmpty())
        coVerify(exactly = 2) { menus.menus(ORG, 7, listOf(wednesday)) }
    }

    @Test
    fun `a failed day shows the error and is retried`() = runTest {
        coEvery { menus.menus(any(), any(), any()) } returns mapOf(wednesday to MensaDayResult.Failed)
        val vm = vmOn(wednesday)
        vm.loadMenus(ORG, listOf(7), listOf(wednesday))
        advanceUntilIdle()
        assertEquals(MensaDayUi.Error, vm.dayMenus.value[MensaDayKey(7, wednesday)])

        coEvery { menus.menus(any(), any(), any()) } throws IllegalStateException("boom")
        vm.loadMenus(ORG, listOf(7), listOf(wednesday))
        advanceUntilIdle()
        assertEquals(MensaDayUi.Error, vm.dayMenus.value[MensaDayKey(7, wednesday)])
        coVerify(exactly = 2) { menus.menus(ORG, 7, listOf(wednesday)) }
    }

    @Test
    fun `names come from the source and another site starts empty`() = runTest {
        coEvery { menus.canteenNames(ORG, listOf(7)) } returns mapOf(7 to "Hauptmensa")
        answerClosed()
        val vm = vmOn(wednesday)
        vm.loadNames(ORG, listOf(7))
        vm.loadMenus(ORG, listOf(7), listOf(wednesday))
        advanceUntilIdle()
        assertEquals(mapOf(7 to "Hauptmensa"), vm.names.value)
        vm.loadNames(ORG, listOf(7))
        coVerify(exactly = 1) { menus.canteenNames(ORG, listOf(7)) }

        coEvery { menus.canteenNames("other.example.org", listOf(7)) } returns emptyMap()
        vm.loadNames("other.example.org", listOf(7))
        assertTrue(vm.names.value.isEmpty())
        assertTrue(vm.dayMenus.value.isEmpty())
    }

    private companion object {
        const val ORG = "studip.example.org"
        const val HALF_DAY_MILLIS = 12 * 60 * 60 * 1_000L
    }
}
