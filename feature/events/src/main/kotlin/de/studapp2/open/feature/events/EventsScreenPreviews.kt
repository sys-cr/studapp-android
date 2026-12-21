// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.ui.theme.StudAppTheme

private const val PREVIEW_START = 1_789_000_000L

private val previewEvents = listOf(
    previewEvent("e1", "Algorithms and Data Structures", PREVIEW_START, "Room 101"),
    previewEvent("e2", "Linear Algebra", PREVIEW_START + 7_200L, null),
    previewEvent("e3", "Software Engineering", PREVIEW_START + 86_400L, "Lecture hall A"),
)

private val previewSlots = listOf(
    ScheduleSlot(
        id = "s1",
        orgId = "org-1",
        title = "Algorithms and Data Structures",
        weekday = 1,
        startMinutes = 10 * 60,
        endMinutes = 12 * 60,
        location = "Room 101",
        courseId = "c1",
    ),
)

private val previewSemester = Semester(
    id = "sem-1",
    title = "Winter semester 2026/27",
    token = "WiSe26",
    begin = 1_790_812_800L,
    end = 1_806_451_199L,
    isCurrent = true,
    visible = true,
    orgId = "org-1",
)

private fun previewEvent(id: String, title: String, start: Long, location: String?) = Event(
    id = id,
    title = title,
    description = null,
    start = start,
    end = start + 5_400L,
    location = location,
    courseId = "c-$id",
    eventType = null,
    orgId = "org-1",
)

private val previewActions = EventsActions(
    onRefresh = {},
    onEventClick = {},
    onSlotTap = {},
    onSemesterSelect = {},
    onSlotColor = {},
    onJumpToday = {},
    onTogglePast = {},
    onSubscribe = {},
    onExport = {},
    onSavePdf = {},
    onPrint = {},
    onSettings = {},
)

@Composable
private fun EventsPreview(state: EventsUiState, timetable: Boolean = false) {
    StudAppTheme {
        EventsContent(
            state = state,
            schedule = EventsSchedule(
                slots = previewSlots,
                semesters = listOf(previewSemester),
                selectedSemester = previewSemester,
            ),
            showPast = false,
            jumpTrigger = 0,
            actions = previewActions,
            startOnTimetable = timetable,
        )
    }
}

@Preview(name = "Loaded", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 2f)
@Composable
private fun EventsLoadedPreview() {
    EventsPreview(EventsUiState.Loaded(previewEvents))
}

@Preview(name = "Timetable", showBackground = true)
@Preview(name = "Timetable dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Timetable large font", showBackground = true, fontScale = 2f)
@Composable
private fun EventsTimetablePreview() {
    EventsPreview(EventsUiState.Loaded(previewEvents), timetable = true)
}

@Preview(name = "Empty", showBackground = true)
@Composable
private fun EventsEmptyPreview() {
    EventsPreview(EventsUiState.Loaded(emptyList()))
}

@Preview(name = "Loading", showBackground = true)
@Composable
private fun EventsLoadingPreview() {
    EventsPreview(EventsUiState.Loading)
}

@Preview(name = "Error", showBackground = true)
@Composable
private fun EventsErrorPreview() {
    EventsPreview(EventsUiState.Error)
}
