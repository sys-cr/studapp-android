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
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
    fun `the list holds the last thirty days and everything ahead`() = runTest {
        // 10:15–11:45, the list opened at 10:30; past sessions stay for the fold.
        val lecture = event("running", start = at(10, 15), end = at(11, 45))
        val inAMonth = event("later", start = at(10, 15) + 40 * DAY, end = at(11, 45) + 40 * DAY)
        val over = event("over", start = at(8, 15), end = at(9, 45))
        val monthAgo = event("month-ago", start = at(8, 15) - 31 * DAY, end = at(9, 45) - 31 * DAY)
        storedEvents = listOf(monthAgo, over, lecture, inAMonth)
        val vm = viewModel(now = at(10, 30))
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(
            listOf("over", "running", "later"),
            (vm.uiState.value as EventsUiState.Loaded).events.map { it.id },
        )
        verify { eventRepository.getEventsInRange(at(10, 30) - 30 * DAY, Long.MAX_VALUE, "org") }
    }

    @Test
    fun `the past fold is one switch for the menu and the list`() = runTest {
        val vm = viewModel()

        vm.toggleShowPast()
        assertEquals(true, vm.showPast.value)
        vm.toggleShowPast()
        assertEquals(false, vm.showPast.value)
    }

    @Test
    fun `an empty store loads until the first sync is through`() = runTest {
        val sync = CompletableDeferred<Unit>()
        coEvery { eventRepository.syncEvents("org") } coAnswers { sync.await() }
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(EventsUiState.Loading, vm.uiState.value)

        sync.complete(Unit)
        advanceUntilIdle()
        assertEquals(EventsUiState.Loaded(emptyList()), vm.uiState.value)
    }

    @Test
    fun `a failed sync on an empty store is an error until a retry gets through`() = runTest {
        coEvery { eventRepository.syncEvents("org") } throws IOException("offline")
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(EventsUiState.Error, vm.uiState.value)

        coEvery { eventRepository.syncEvents("org") } returns Unit
        vm.refresh()
        advanceUntilIdle()
        assertEquals(EventsUiState.Loaded(emptyList()), vm.uiState.value)
    }

    @Test
    fun `a failed sync keeps the stored sessions`() = runTest {
        coEvery { eventRepository.syncEvents("org") } throws IOException("offline")
        storedEvents = listOf(event("cached", start = at(10, 15), end = at(11, 45)))
        val vm = viewModel(now = at(10, 30))
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(listOf("cached"), (vm.uiState.value as EventsUiState.Loaded).events.map { it.id })
    }

    @Test
    fun `a jump to today is gone once the list took it`() = runTest {
        val vm = viewModel()
        vm.jumpToToday()
        assertEquals(1, vm.jumpToday.value)
        vm.jumpHandled()
        assertEquals(0, vm.jumpToday.value)
    }

    @Test
    fun `stored sessions show at once while the sync runs`() = runTest {
        coEvery { eventRepository.syncEvents("org") } coAnswers { awaitCancellation() }
        storedEvents = listOf(event("cached", start = at(10, 15), end = at(11, 45)))
        val vm = viewModel(now = at(10, 30))
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(listOf("cached"), (vm.uiState.value as EventsUiState.Loaded).events.map { it.id })
    }

    @Test
    fun `a failed timetable sync is reported, a later one clears it`() = runTest {
        coEvery { scheduleRepository.syncSchedule("org", any()) } throws IOException("offline")
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(ScheduleStatus.FAILED, vm.scheduleStatus.value)

        coEvery { scheduleRepository.syncSchedule("org", any()) } returns Unit
        vm.refresh()
        advanceUntilIdle()
        assertEquals(ScheduleStatus.READY, vm.scheduleStatus.value)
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
    fun `a refresh reads the store again after it failed, and a failed sync is told`() = runTest {
        every { eventRepository.getEventsInRange(any(), any(), "org") } returnsMany listOf(
            flow { throw java.io.IOException("store") },
            flowOf(emptyList()),
        )
        val vm = viewModel()
        var told = 0
        backgroundScope.launch { vm.uiState.collect {} }
        backgroundScope.launch { vm.refreshFailed.collect { told++ } }
        advanceUntilIdle()
        assertEquals(EventsUiState.Error, vm.uiState.value)

        vm.refresh()
        advanceUntilIdle()
        runCurrent()
        assertEquals(EventsUiState.Loaded(emptyList()), vm.uiState.value)
        assertEquals(0, told)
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
