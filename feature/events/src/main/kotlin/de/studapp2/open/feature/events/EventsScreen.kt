// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.EventPlace
import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.ui.components.RefreshFailedNotice
import de.studapp2.open.ui.components.StudAppCourseColorSheet
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppSegmented
import de.studapp2.open.ui.components.StudAppSemesterPicker
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import java.time.LocalDate

/** Names [EventsContent] in the state holder of [EventsScreen]. */
private const val EVENTS_CONTENT_KEY = "events"

/** Top-level switch: personal appointment list vs. recurring timetable. */
private enum class EventsTab { LIST, TIMETABLE }

@Composable
fun EventsScreen(
    viewModel: EventsViewModel,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
    onOpenCourse: ((String) -> Unit)? = null,
    orgId: String = "",
    jsonApiBaseUrl: String = "",
    appPreferences: AppPreferences? = null,
    subscribeViewModel: CalendarSubscribeViewModel? = null,
    openEventId: String? = null,
    onEventConsumed: () -> Unit = {},
) {
    // Detail selection is kept as an id so it survives recreation; the event is
    // resolved from the loaded list.
    var selectedEventId by rememberSaveable { mutableStateOf<String?>(null) }
    var showSubscribe by rememberSaveable { mutableStateOf(false) }
    OpenRequestedEvent(openEventId, onEventConsumed) { selectedEventId = it }
    EventsSubscribeOverlay(
        show = showSubscribe && jsonApiBaseUrl.isNotEmpty() && appPreferences != null,
        orgId = orgId,
        jsonApiBaseUrl = jsonApiBaseUrl,
        prefs = appPreferences,
        subscribeViewModel = subscribeViewModel,
        onDismiss = { showSubscribe = false },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val slots by viewModel.slots.collectAsStateWithLifecycle()
    val semesters by viewModel.semesters.collectAsStateWithLifecycle()
    val selectedSemester by viewModel.selectedSemester.collectAsStateWithLifecycle()
    val events = (state as? EventsUiState.Loaded)?.events ?: emptyList()
    val selectedEvent = selectedEventId?.let { id -> events.firstOrNull { it.id == id } }
    // Only the open session asks the site for its rooms, never the list rows.
    val selectedPlaces by produceState(emptyList<EventPlace>(), selectedEvent?.id) {
        value = selectedEvent?.let { viewModel.places(it) }.orEmpty()
    }
    RefreshFailedNotice(viewModel.refreshFailed)
    // Keeps the tab and the scroll position while the detail covers the list.
    val listStates = rememberSaveableStateHolder()
    selectedEvent?.let { ev ->
        BackHandler { selectedEventId = null }
        EventDetailScreen(
            event = ev,
            places = selectedPlaces,
            onBack = { selectedEventId = null },
            modifier = modifier,
            onOpenCourse = onOpenCourse?.let { open ->
                { id ->
                    selectedEventId = null
                    open(id)
                }
            },
        )
        return
    }
    val context = LocalContext.current
    val scheduleTitle = selectedSemester?.let { stringResource(R.string.events_pdf_title_semester, it.title) }
        ?: stringResource(R.string.events_pdf_title)
    val courseAccents by viewModel.courseAccents.collectAsStateWithLifecycle()
    val colors = studAppColors()
    val timeFormat = rememberDateFormat(LocalizedDateFormat.Style.TIME)
    // Weekday headers drawn into the exported / printed weekly timetable grid.
    val scheduleLabels = ScheduleLabels(
        weekdays = listOf(
            stringResource(R.string.events_weekday_mon),
            stringResource(R.string.events_weekday_tue),
            stringResource(R.string.events_weekday_wed),
            stringResource(R.string.events_weekday_thu),
            stringResource(R.string.events_weekday_fri),
            stringResource(R.string.events_weekday_sat),
            stringResource(R.string.events_weekday_sun),
        ),
        printFailed = stringResource(R.string.events_print_failed),
        toneOf = { slot -> colors.slotTone(slot, courseAccents).toArgb() },
        timeOf = { slot -> slot.timeRange(timeFormat) },
    )
    val showPast by viewModel.showPast.collectAsStateWithLifecycle()
    val jumpTrigger by viewModel.jumpToday.collectAsStateWithLifecycle()
    val scheduleStatus by viewModel.scheduleStatus.collectAsStateWithLifecycle()
    // The block whose course colour is being picked.
    var colorSlotId by rememberSaveable { mutableStateOf<String?>(null) }

    listStates.SaveableStateProvider(EVENTS_CONTENT_KEY) {
        EventsContent(
            state = state,
            schedule = EventsSchedule(
                slots = slots,
                semesters = semesters,
                selectedSemester = selectedSemester,
                courseAccents = courseAccents,
                status = scheduleStatus,
            ),
            showPast = showPast,
            jumpTrigger = jumpTrigger,
            actions = EventsActions(
                onRefresh = viewModel::refresh,
                onEventClick = { selectedEventId = it.id },
                onSlotTap = resolveSlotTap(events, onOpenCourse) { selectedEventId = it.id },
                onSlotColor = { colorSlotId = it.id },
                onSemesterSelect = { viewModel.selectSemester(it.id) },
                onJumpToday = viewModel::jumpToToday,
                onJumpHandled = viewModel::jumpHandled,
                onTogglePast = viewModel::toggleShowPast,
                onSubscribe = { showSubscribe = true },
                // The entries stay in the menu as on iOS; with nothing to hand over they do nothing.
                onExport = { exportEventsToCalendar(context, events) },
                onSavePdf = { exportSchedulePdf(context, scheduleTitle, slots, scheduleLabels) },
                onPrint = { printSchedule(context, scheduleTitle, slots, scheduleLabels) },
                onSettings = onOpenSettings,
            ),
            modifier = modifier,
        )
    }
    SlotColorSheet(
        slot = slots.firstOrNull { it.id == colorSlotId },
        accents = courseAccents,
        onSelect = viewModel::setCourseColor,
        onDismiss = { colorSlotId = null },
    )
}

/**
 * Colour of the course behind [slot]. Personal entries carry no course, so
 * nothing is shown for them.
 */
@Composable
private fun SlotColorSheet(
    slot: ScheduleSlot?,
    accents: Map<String, Int?>,
    onSelect: (String, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val courseId = slot?.courseId ?: return
    StudAppCourseColorSheet(
        courseTitle = slot.displayTitle,
        selected = accents[courseId],
        onSelect = { group -> onSelect(courseId, group) },
        onDismiss = onDismiss,
    )
}

/** Timetable inputs for [EventsContent]: the selected semester's weekly recurring slots. */
data class EventsSchedule(
    val slots: List<ScheduleSlot>,
    val semesters: List<Semester> = emptyList(),
    val selectedSemester: Semester? = null,
    /** Course id → Stud.IP group colour for timetable blocks. */
    val courseAccents: Map<String, Int?> = emptyMap(),
    /** ISO weekday (1 = Monday) whose column header is highlighted as today. */
    val todayWeekday: Int = LocalDate.now().dayOfWeek.value,
    /** Whether the slots are still loading or failed to load; matters only while there are none. */
    val status: ScheduleStatus = ScheduleStatus.READY,
)

/** Callbacks for [EventsContent], grouped to keep its parameter list small. */
data class EventsActions(
    val onRefresh: () -> Unit,
    val onEventClick: (Event) -> Unit,
    val onSlotTap: (ScheduleSlot) -> Unit,
    val onSlotColor: (ScheduleSlot) -> Unit,
    val onSemesterSelect: (Semester) -> Unit,
    val onJumpToday: () -> Unit,
    val onTogglePast: () -> Unit,
    val onSubscribe: () -> Unit,
    val onExport: () -> Unit,
    val onSavePdf: () -> Unit,
    val onPrint: () -> Unit,
    val onSettings: (() -> Unit)?,
    val onJumpHandled: () -> Unit = {},
)

/**
 * Stateless events tab: header menu, list/timetable toggle and the dispatched content.
 * [startOnTimetable] opens on the timetable instead of the list.
 */
@Composable
fun EventsContent(
    state: EventsUiState,
    schedule: EventsSchedule,
    showPast: Boolean,
    jumpTrigger: Int,
    actions: EventsActions,
    modifier: Modifier = Modifier,
    startOnTimetable: Boolean = false,
) {
    var tab by rememberSaveable { mutableStateOf(if (startOnTimetable) EventsTab.TIMETABLE else EventsTab.LIST) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    EventsHelpOverlay(show = showHelp, onDismiss = { showHelp = false })

    CompositionLocalProvider(LocalCourseAccents provides schedule.courseAccents) {
        StudAppPageBackground(modifier = modifier) {
            Column(Modifier.fillMaxSize()) {
                StudAppMainNavBar(
                    title = stringResource(R.string.events_title),
                    trailing = {
                        EventsActionMenu(
                            actions = EventsMenuActions(
                                onHelp = { showHelp = true },
                                onJumpToday = actions.onJumpToday,
                                onTogglePast = actions.onTogglePast,
                                onSubscribe = actions.onSubscribe,
                                onExport = actions.onExport,
                                onSavePdf = actions.onSavePdf,
                                onPrint = actions.onPrint,
                                onSettings = actions.onSettings,
                            ),
                            showPast = showPast,
                        )
                    },
                )
                EventsModeContent(
                    tab = tab,
                    onTabChange = { tab = it },
                    state = state,
                    schedule = schedule,
                    actions = actions,
                    list = ListModeState(showPast = showPast, jumpTrigger = jumpTrigger),
                )
            }
        }
    }
}

/** Top toggle (list / timetable), the timetable's semester picker and the dispatched content. */
@Composable
private fun EventsModeContent(
    tab: EventsTab,
    onTabChange: (EventsTab) -> Unit,
    state: EventsUiState,
    schedule: EventsSchedule,
    actions: EventsActions,
    list: ListModeState,
) {
    val listLabel = stringResource(R.string.events_tab_list)
    val timetableLabel = stringResource(R.string.events_tab_timetable)
    StudAppSegmented(
        selection = tab,
        options = listOf(EventsTab.LIST, EventsTab.TIMETABLE),
        onSelect = onTabChange,
        label = { if (it == EventsTab.LIST) listLabel else timetableLabel },
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.s),
    )
    HorizontalDivider(color = studAppColors().separator)
    when (tab) {
        EventsTab.LIST -> ListMode(
            state = state,
            mode = list,
            actions = ListModeActions(
                onRefresh = actions.onRefresh,
                onTogglePast = actions.onTogglePast,
                onEventClick = actions.onEventClick,
                onJumpHandled = actions.onJumpHandled,
            ),
        )
        EventsTab.TIMETABLE -> {
            if (schedule.semesters.isNotEmpty()) {
                StudAppSemesterPicker(
                    semesters = schedule.semesters,
                    selected = schedule.selectedSemester,
                    onSelect = actions.onSemesterSelect,
                )
                HorizontalDivider(color = studAppColors().separator)
            }
            WeekTimetable(
                slots = schedule.slots,
                todayWeekday = schedule.todayWeekday,
                status = schedule.status,
                onSlotClick = actions.onSlotTap,
                onSlotColor = actions.onSlotColor,
            )
        }
    }
}

/** Calendar-subscribe bottom sheet, shown only when [show] and inputs are present. */
@Composable
private fun EventsSubscribeOverlay(
    show: Boolean,
    orgId: String,
    jsonApiBaseUrl: String,
    prefs: AppPreferences?,
    subscribeViewModel: CalendarSubscribeViewModel?,
    onDismiss: () -> Unit,
) {
    if (show && prefs != null) {
        CalendarSubscribeSheet(
            orgId = orgId,
            jsonApiBaseUrl = jsonApiBaseUrl,
            prefs = prefs,
            onDismiss = onDismiss,
            viewModel = subscribeViewModel,
        )
    }
}

/** Help sheet for the events screen, shown only when [show]. */
@Composable
private fun EventsHelpOverlay(show: Boolean, onDismiss: () -> Unit) {
    if (show) {
        StudAppHelpSheet(
            title = stringResource(R.string.events_help_title),
            body = stringResource(R.string.events_help_body),
            icon = Icons.Default.CalendarMonth,
            onDismiss = onDismiss,
        )
    }
}

/** Callbacks for the events header overflow menu, grouped to keep the menu's
 *  parameter list small. */
private data class EventsMenuActions(
    val onHelp: () -> Unit,
    val onJumpToday: () -> Unit,
    val onTogglePast: () -> Unit,
    val onSubscribe: () -> Unit,
    val onExport: () -> Unit,
    val onSavePdf: () -> Unit,
    val onPrint: () -> Unit,
    val onSettings: (() -> Unit)?,
)

/**
 * Header menu of the events tab, in the order of the iOS menu: help; jump to
 * today and the past fold; subscribing, exporting, the PDF and printing. The
 * settings close it, as in the other tabs of the Android app.
 */
@Composable
private fun EventsActionMenu(actions: EventsMenuActions, showPast: Boolean) {
    StudAppHeaderActionMenu(
        contentDescription = stringResource(R.string.events_menu),
    ) { dismiss ->
        val item: (() -> Unit) -> () -> Unit = { action ->
            {
                dismiss()
                action()
            }
        }
        EventsMenuItem(R.string.events_help, Icons.AutoMirrored.Filled.HelpOutline, item(actions.onHelp))
        HorizontalDivider()
        EventsMenuItem(R.string.events_jump_today, Icons.Default.Today, item(actions.onJumpToday))
        EventsMenuItem(
            R.string.events_show_past,
            if (showPast) Icons.Default.VisibilityOff else Icons.Default.Visibility,
            item(actions.onTogglePast),
        )
        HorizontalDivider()
        EventsMenuItem(R.string.events_subscribe_menu, Icons.Default.EditCalendar, item(actions.onSubscribe))
        EventsMenuItem(R.string.events_export_calendar, Icons.Default.IosShare, item(actions.onExport))
        EventsMenuItem(R.string.events_save_pdf, Icons.Default.Description, item(actions.onSavePdf))
        EventsMenuItem(R.string.events_print, Icons.Default.Print, item(actions.onPrint))
        actions.onSettings?.let { settings ->
            HorizontalDivider()
            EventsMenuItem(R.string.events_settings, Icons.Default.Settings, item(settings))
        }
    }
}

@Composable
private fun EventsMenuItem(
    labelRes: Int,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    StudAppMenuItem(
        icon = icon,
        text = stringResource(labelRes),
        onClick = onClick,
    )
}

/**
 * Resolves a timetable-slot tap to the matching event detail (see
 * [slotTargetEvent]); if the events list has none, fall back to opening the
 * course. Mirrors iOS handleScheduleSlotTap.
 */
private fun resolveSlotTap(
    events: List<Event>,
    onOpenCourse: ((String) -> Unit)?,
    onEventResolved: (Event) -> Unit,
): (ScheduleSlot) -> Unit = { slot ->
    val courseId = slot.courseId
    val target = slotTargetEvent(events, courseId, System.currentTimeMillis() / 1000)
    when {
        target != null -> onEventResolved(target)
        courseId != null -> onOpenCourse?.invoke(courseId)
    }
}

/** A session tapped elsewhere (the home cover) opens here directly. */
@Composable
private fun OpenRequestedEvent(eventId: String?, onConsumed: () -> Unit, open: (String) -> Unit) {
    LaunchedEffect(eventId) {
        if (eventId != null) {
            open(eventId)
            onConsumed()
        }
    }
}
