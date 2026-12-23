// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.core.domain.Event
import de.studapp2.open.feature.events.CalendarSubscribeForm
import de.studapp2.open.feature.events.CalendarSubscribeViewModel
import de.studapp2.open.feature.events.EventDetailScreen
import de.studapp2.open.feature.events.EventsActions
import de.studapp2.open.feature.events.EventsContent
import de.studapp2.open.feature.events.EventsSchedule
import de.studapp2.open.feature.events.EventsUiState
import de.studapp2.open.feature.events.ScheduleStatus
import de.studapp2.open.feature.events.SubscribeForm
import de.studapp2.open.feature.events.SubscribeFormActions
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * States of the events tab beyond the two tab-root images: loading, empty,
 * error, the past-events fold, the timetable's loading, error, empty and
 * landscape layouts, the event detail and the calendar-subscribe form.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class EventsSnapshotTest {
    @Test
    fun loading() = snapshotMatrix("events_loading") { Still { Events(EventsUiState.Loading) } }

    @Test
    fun empty() = snapshotMatrix("events_empty") { Events(EventsUiState.Loaded(emptyList())) }

    @Test
    fun error() = snapshotMatrix("events_error") { Events(EventsUiState.Error) }

    /** A running session, a cancelled one later today, tomorrow; past ones folded away. */
    @Test
    fun agenda() = snapshotMatrix("events_agenda") { Events(EventsUiState.Loaded(agendaEvents)) }

    /** Only past sessions left: the hint row and the toggle. */
    @Test
    fun onlyPast() = snapshotMatrix("events_only_past") {
        Events(EventsUiState.Loaded(agendaEvents.filter { it.end < NOW }))
    }

    @Test
    fun pastShown() = snapshotMatrix("events_past_shown") {
        Events(EventsUiState.Loaded(agendaEvents), showPast = true)
    }

    @Test
    fun timetableEmpty() = snapshotMatrix("events_timetable_empty") {
        Events(EventsUiState.Loaded(emptyList()), timetable = true, slots = false)
    }

    @Test
    fun timetableLoading() = snapshotMatrix("events_timetable_loading") {
        Still {
            Events(EventsUiState.Loaded(emptyList()), timetable = true, slots = false, status = ScheduleStatus.LOADING)
        }
    }

    @Test
    fun timetableError() = snapshotMatrix("events_timetable_error") {
        Events(EventsUiState.Loaded(emptyList()), timetable = true, slots = false, status = ScheduleStatus.FAILED)
    }

    @Test
    fun subscribeManual() = snapshotMatrix("calendar_subscribe_manual") {
        CalendarSubscribeForm(
            form = SubscribeForm(automatic = false, switchedOff = true, key = "ab12", keyInvalid = true),
            actions = subscribeActions,
        )
    }

    @Test
    fun subscribeAutomatic() = snapshotMatrix("calendar_subscribe_automatic") {
        CalendarSubscribeForm(
            form = SubscribeForm(automatic = true, failure = CalendarSubscribeViewModel.Failure.FETCH),
            actions = subscribeActions,
        )
    }

    @Test
    @Config(qualifiers = "+land")
    fun timetableLandscape() = snapshotMatrix("events_timetable_landscape") {
        Events(EventsUiState.Loaded(emptyList()), timetable = true)
    }

    @Test
    fun detail() = snapshotMatrix("event_detail") {
        EventDetailScreen(event = agendaEvents[1], onBack = {}, onOpenCourse = {})
    }

    @Test
    fun detailCancelled() = snapshotMatrix("event_detail_cancelled") {
        EventDetailScreen(event = agendaEvents[2], onBack = {}, onOpenCourse = {})
    }

    @Test
    fun detailPast() = snapshotMatrix("event_detail_past") {
        EventDetailScreen(event = agendaEvents[0], onBack = {})
    }
}

/** The instant the snapshot matrix pins as "now", in epoch seconds: Thursday 05:26 UTC. */
private const val NOW = SnapshotFixtures.START + 5 * 3_600

/** Thursday 00:00 UTC, the day of [NOW]. */
private const val DAY = SnapshotFixtures.START - SnapshotFixtures.START % 86_400

private val agendaEvents = listOf(
    agendaEvent("a0", "Linear Algebra", DAY + 2 * 3_600, "Lecture hall A", course = "c2"),
    agendaEvent("a1", "Algorithms and Data Structures", DAY + 4 * 3_600 + 1_800, "Room 101", course = "c1").copy(
        categories = listOf("Lecture"),
        description = "<p>Bring the exercise sheet from last week.</p>",
    ),
    agendaEvent("a2", "Software Engineering", DAY + 9 * 3_600, "Room 012", course = "c3").copy(isCancelled = true),
    agendaEvent(
        "a3",
        "Empirical Methods in Social Research",
        DAY + 86_400 + 10 * 3_600 + 900,
        "Building 1502, Lecture hall II",
        course = "c4",
    ).copy(categories = listOf("Seminar")),
)

private fun agendaEvent(id: String, title: String, start: Long, location: String?, course: String) = Event(
    id = id,
    title = title,
    description = null,
    start = start,
    end = start + 5_400L,
    location = location,
    courseId = course,
    eventType = null,
    orgId = SnapshotFixtures.ORG,
)

/** Draws endless spinners as a still arc, so the capture does not wait for them to settle. */
@Composable
private fun Still(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalInspectionMode provides true, content = content)
}

private val subscribeActions = SubscribeFormActions(
    onClose = {},
    onKeyChange = {},
    onOpenProfile = {},
    onSubscribe = {},
    onReset = {},
)

@Composable
private fun Events(
    state: EventsUiState,
    showPast: Boolean = false,
    timetable: Boolean = false,
    slots: Boolean = true,
    status: ScheduleStatus = ScheduleStatus.READY,
) {
    EventsContent(
        state = state,
        schedule = EventsSchedule(
            slots = if (slots) SnapshotFixtures.timetableSlots else emptyList(),
            semesters = listOf(SnapshotFixtures.semester),
            selectedSemester = SnapshotFixtures.semester,
            todayWeekday = 4,
            status = status,
        ),
        showPast = showPast,
        jumpTrigger = 0,
        actions = EventsActions(
            onRefresh = {},
            onEventClick = {},
            onSlotTap = {},
            onSlotColor = {},
            onSemesterSelect = {},
            onJumpToday = {},
            onTogglePast = {},
            onSubscribe = {},
            onExport = {},
            onSavePdf = {},
            onPrint = {},
            onSettings = {},
        ),
        startOnTimetable = timetable,
    )
}
