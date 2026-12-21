// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.EventRepository
import de.studapp2.open.core.repository.ScheduleRepository
import de.studapp2.open.core.repository.SemesterRepository
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class EventsViewModelTest {

    @BeforeEach
    fun setup() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterEach
    fun teardown() = Dispatchers.resetMain()

    private val summer = semester("sose", begin = 1_775_000_000L, end = 1_790_000_000L, isCurrent = true)
    private val winter = semester("wise", begin = 1_790_000_001L, end = 1_806_000_000L, isCurrent = false)

    private val summerSlots = listOf(slot("s1"))
    private val winterSlots = listOf(slot("w1"), slot("w2"))

    private val scheduleRepository = mockk<ScheduleRepository>(relaxed = true) {
        every { getSlots("org", "sose") } returns flowOf(summerSlots)
        every { getSlots("org", "wise") } returns flowOf(winterSlots)
    }

    private val courseRepository = mockk<CourseRepository>(relaxed = true) {
        every { getAllCourses(any()) } returns flowOf(emptyList())
    }

    /** Event store that answers range queries by the DAO's overlap rule. */
    private var storedEvents: List<Event> = emptyList()
    private val eventRepository = mockk<EventRepository>(relaxed = true) {
        every { getEventsInRange(any(), any(), any()) } answers {
            val (from, until) = firstArg<Long>() to secondArg<Long>()
            flowOf(storedEvents.filter { it.overlaps(from, until) }.sortedBy { it.start })
        }
    }

    private fun viewModel(
        semesters: List<Semester> = listOf(summer, winter),
        now: Long = 1_780_000_000L,
    ) = EventsViewModel(
        repository = eventRepository,
        scheduleRepository = scheduleRepository,
        courseRepository = courseRepository,
        semesterRepository = mockk<SemesterRepository>(relaxed = true) {
            every { getVisibleSemesters("org") } returns MutableStateFlow(semesters)
        },
        orgId = "org",
        // Default: inside the summer semester.
        clock = Clock.fixed(Instant.ofEpochSecond(now), ZoneOffset.UTC),
    )

    @Test
    fun `a colour picked on a timetable block is stored for its course`() = runTest {
        val vm = viewModel()
        vm.setCourseColor("c1", 4)
        advanceUntilIdle()

        coVerify(exactly = 1) { courseRepository.setCourseColor("c1", "org", 4) }
    }

    @Test
    fun `a lecture that has started is still listed`() = runTest {
        // 10:15–11:45, the list opened at 10:30 (it must not vanish).
        val lecture = event("running", start = at(10, 15), end = at(11, 45))
        val tomorrow = event("tomorrow", start = at(10, 15) + DAY, end = at(11, 45) + DAY)
        val over = event("over", start = at(8, 15), end = at(9, 45))
        storedEvents = listOf(over, lecture, tomorrow)
        val vm = viewModel(now = at(10, 30))
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(listOf("running", "tomorrow"), (vm.uiState.value as EventsUiState.Loaded).events.map { it.id })
        verify { eventRepository.getEventsInRange(at(10, 30), at(10, 30) + 14 * DAY, "org") }
    }

    @Test
    fun `showing past events reaches back thirty days`() = runTest {
        val over = event("over", start = at(8, 15), end = at(9, 45))
        val monthAgo = event("month-ago", start = at(8, 15) - 31 * DAY, end = at(9, 45) - 31 * DAY)
        storedEvents = listOf(monthAgo, over)
        val vm = viewModel(now = at(10, 30))
        backgroundScope.launch { vm.uiState.collect {} }

        vm.toggleShowPast()
        advanceUntilIdle()

        assertEquals(true, vm.showPast.value)
        assertEquals(listOf("over"), (vm.uiState.value as EventsUiState.Loaded).events.map { it.id })
    }

    @Test
    fun `a failing event store is an error, not an empty day`() = runTest {
        every { eventRepository.getEventsInRange(any(), any(), any()) } returns flow { throw IOException("disk") }
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(EventsUiState.Error, vm.uiState.value)
    }

    /** Epoch seconds of [hour]:[minute] UTC on a fixed summer-semester day. */
    private fun at(hour: Int, minute: Int): Long = DAY_START + hour * 3_600L + minute * 60L

    private fun event(id: String, start: Long, end: Long) = Event(
        id = id,
        title = id,
        description = null,
        start = start,
        end = end,
        location = null,
        courseId = null,
        eventType = null,
        orgId = "org",
    )

    private companion object {
        const val DAY = 86_400L

        // 2026-05-28 00:00 UTC, inside the summer semester of the fixtures.
        const val DAY_START = 1_779_926_400L
    }

    @Test
    fun `opens on the current semester and syncs its schedule`() = runTest {
        val vm = viewModel()
        val collector = backgroundScope.launch { vm.slots.collect {} }
        advanceUntilIdle()

        assertEquals("sose", vm.selectedSemester.value?.id)
        assertEquals(summerSlots, vm.slots.value)
        coVerify(exactly = 1) { scheduleRepository.syncSchedule("org", summer) }
        coVerify(exactly = 0) { scheduleRepository.syncSchedule("org", winter) }
        collector.cancel()
    }

    @Test
    fun `selecting another semester shows and syncs only that semester`() = runTest {
        val vm = viewModel()
        val collector = backgroundScope.launch { vm.slots.collect {} }
        advanceUntilIdle()

        vm.selectSemester("wise")
        advanceUntilIdle()

        assertEquals("wise", vm.selectedSemester.value?.id)
        assertEquals(winterSlots, vm.slots.value)
        coVerify(exactly = 1) { scheduleRepository.syncSchedule("org", winter) }

        // Back to the first semester: served from its own cache, synced again.
        vm.selectSemester("sose")
        advanceUntilIdle()
        assertEquals(summerSlots, vm.slots.value)
        coVerify(exactly = 2) { scheduleRepository.syncSchedule("org", summer) }
        collector.cancel()
    }

    @Test
    fun `refresh re-syncs the selected semester`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.selectSemester("wise")
        advanceUntilIdle()

        vm.refresh()
        advanceUntilIdle()

        coVerify(exactly = 2) { scheduleRepository.syncSchedule("org", winter) }
    }

    @Test
    fun `no semesters means no timetable and no schedule request`() = runTest {
        val vm = viewModel(semesters = emptyList())
        val collector = backgroundScope.launch { vm.slots.collect {} }
        advanceUntilIdle()

        assertEquals(null, vm.selectedSemester.value)
        assertEquals(emptyList<ScheduleSlot>(), vm.slots.value)
        coVerify(exactly = 0) { scheduleRepository.syncSchedule(any(), any()) }
        collector.cancel()
    }

    private fun semester(id: String, begin: Long, end: Long, isCurrent: Boolean) = Semester(
        id = id,
        title = id,
        token = id,
        begin = begin,
        end = end,
        isCurrent = isCurrent,
        visible = true,
        orgId = "org",
    )

    private fun slot(id: String) = ScheduleSlot(
        id = id,
        orgId = "org",
        title = id,
        weekday = 1,
        startMinutes = 600,
        endMinutes = 690,
        location = null,
    )
}
