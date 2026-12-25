// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Event
import de.studapp2.open.ui.components.LocalNowMillis
import de.studapp2.open.ui.components.StudAppCancelledMark
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppLoadingIndicator
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.StudAppColors
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import de.studapp2.open.ui.R as UiR

/** Height below which an event card does not shrink (iOS `EventListRow`). */
private val ROW_MIN_HEIGHT = 88.dp

/** Width of the start/end time column (iOS 56 pt). */
private val TIME_COLUMN_WIDTH = 56.dp

/** What the list shows besides the events: the past fold and the jump request. */
internal data class ListModeState(val showPast: Boolean, val jumpTrigger: Int)

/** Callbacks of the list mode. */
internal data class ListModeActions(
    val onRefresh: () -> Unit,
    val onTogglePast: () -> Unit,
    val onEventClick: (Event) -> Unit,
    val onJumpHandled: () -> Unit,
)

/** The appointment list: loading, error, empty or the day sections (iOS `EventsView`). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ListMode(state: EventsUiState, mode: ListModeState, actions: ListModeActions) {
    // Pull to refresh re-syncs; the list itself stays up while it runs, as on iOS.
    PullToRefreshBox(isRefreshing = false, onRefresh = actions.onRefresh, modifier = Modifier.fillMaxSize()) {
        when (state) {
            is EventsUiState.Loading -> StudAppLoadingIndicator(
                title = stringResource(R.string.events_loading),
                contentDescription = stringResource(R.string.events_loading_a11y),
            )
            is EventsUiState.Error -> StudAppErrorState(
                title = stringResource(R.string.events_error_title),
                message = stringResource(R.string.events_error_message),
                retryLabel = stringResource(R.string.events_retry),
                onRetry = actions.onRefresh,
            )
            is EventsUiState.Loaded -> {
                val events = remember(state.events) { distinctOccurrences(state.events) }
                if (events.isEmpty()) {
                    StudAppEmptyState(
                        icon = Icons.Default.CalendarMonth,
                        title = stringResource(R.string.events_empty_title),
                        description = stringResource(R.string.events_empty_desc),
                        actionLabel = stringResource(R.string.events_empty_reload),
                        onAction = actions.onRefresh,
                    )
                } else {
                    EventTimelineList(events, mode, actions)
                }
            }
        }
    }
}

/**
 * Upcoming days ascending (the next session on top), then, when unfolded, the
 * past days newest first; the fold row closes the list.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EventTimelineList(events: List<Event>, mode: ListModeState, actions: ListModeActions) {
    // Whole minutes, so the split is not recomputed on every recomposition.
    val nowSeconds = LocalNowMillis.current() / 60_000 * 60
    val zone = ZoneId.systemDefault()
    val split = remember(events, nowSeconds) {
        val today = Instant.ofEpochSecond(nowSeconds).atZone(zone).toLocalDate()
        splitByTime(groupEventsByDay(events, today, zone), nowSeconds)
    }
    val hasPast = split.past.isNotEmpty()
    val displayed = if (mode.showPast) split.future + split.past else split.future
    val showHint = displayed.isEmpty() && hasPast
    val listState = rememberLazyListState()
    val scrollScope = rememberCoroutineScope()
    LaunchedEffect(mode.jumpTrigger) {
        if (mode.jumpTrigger == 0) return@LaunchedEffect
        // Taken at once and scrolled in a scope of its own: resetting the trigger ends this effect.
        actions.onJumpHandled()
        val target = jumpTargetSection(displayed) ?: return@LaunchedEffect
        val offset = if (showHint) 1 else 0
        scrollScope.launch {
            listState.animateScrollToItem(offset + displayed.take(target).sumOf { 1 + it.events.size })
        }
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = bottomBarPadding()) {
        if (showHint) item(key = "hint") { NoUpcomingHint() }
        daySections(split.future, keyPrefix = "f", onEventClick = actions.onEventClick)
        if (mode.showPast) daySections(split.past, keyPrefix = "p", onEventClick = actions.onEventClick)
        if (hasPast) {
            item(key = "past-toggle") {
                PastToggleRow(showPast = mode.showPast, onClick = actions.onTogglePast)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.daySections(
    sections: List<EventDaySection>,
    keyPrefix: String,
    onEventClick: (Event) -> Unit,
) {
    sections.forEach { section ->
        stickyHeader(key = "$keyPrefix-h-${section.dayKey}") { EventDayHeader(section) }
        // Position keys: a site may send one id twice, so neither id nor start is unique.
        itemsIndexed(section.events, key = { index, _ -> "$keyPrefix-${section.dayKey}-$index" }) { _, event ->
            EventListRow(
                event = event,
                onClick = { onEventClick(event) },
                modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xxs),
            )
        }
    }
}

/** Shown above the fold row when only past sessions are left, so the list does not look empty. */
@Composable
private fun NoUpcomingHint() {
    val colors = studAppColors()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.EventAvailable,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(Spacing.s))
        Text(
            stringResource(R.string.events_empty_title),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

/** The brand row at the end of the list that folds the past sessions in and out. */
@Composable
private fun PastToggleRow(showPast: Boolean, onClick: () -> Unit) {
    val colors = studAppColors()
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.m)
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(colors.accent, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (showPast) Icons.Default.KeyboardArrowUp else Icons.Default.History,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(Spacing.s))
        Text(
            stringResource(if (showPast) R.string.events_list_hide_past else R.string.events_list_show_past),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

/**
 * Sticky day header: today in the brand colour, bold and with a dot (three
 * channels, never colour alone), other days plain; the full date on the right.
 */
@Composable
private fun EventDayHeader(section: EventDaySection) {
    val colors = studAppColors()
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochSecond(section.dayKey).atZone(zone).toLocalDate()
    val isToday = section.bucket == DayBucket.TODAY
    val label = when (section.bucket) {
        DayBucket.TODAY -> stringResource(R.string.events_day_today)
        DayBucket.TOMORROW -> stringResource(R.string.events_section_tomorrow)
        DayBucket.YESTERDAY -> stringResource(R.string.events_section_yesterday)
        DayBucket.OTHER -> date.dayOfWeek.getDisplayName(TextStyle.FULL, LocalConfiguration.current.locales[0])
    }
    val fullDate = rememberDateFormat(LocalizedDateFormat.Style.WEEKDAY_DAY_MONTH).format(date)
    Row(
        Modifier
            .fillMaxWidth()
            // Opaque, so the cards scrolling underneath do not show through.
            .background(colors.background)
            .padding(horizontal = Spacing.l, vertical = 14.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        if (isToday) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(colors.accent))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
            color = if (isToday) colors.accent else colors.onBackground,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = fullDate,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
        )
    }
}

/**
 * One event card (iOS `EventListRow`): an 8 dp stripe in the course colour,
 * start and end time, title, cancelled mark, room, categories, a pill for a
 * running session and a chevron. A running session also gets a brand wash and
 * a brand outline.
 */
@Composable
private fun EventListRow(event: Event, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = studAppColors()
    val timeFmt = rememberDateFormat(LocalizedDateFormat.Style.TIME)
    val startStr = timeFmt.formatEpochSeconds(event.start)
    val endStr = timeFmt.formatEpochSeconds(event.end)
    val title = event.displayTitle ?: stringResource(R.string.events_default_title)
    // A cancelled session never shows as running.
    val live = event.isOngoing(LocalNowMillis.current() / 1000) && !event.isCancelled
    val stripeColor = when {
        live -> colors.accent
        // The course's colour group, like everywhere else in the app.
        !event.courseId.isNullOrEmpty() -> event.courseId!!.let {
            colors.colorForCourse(LocalCourseAccents.current[it], it)
        }
        else -> colors.accent
    }
    val shape = RoundedCornerShape(Radius.card)
    val cancelledPrefix = stringResource(UiR.string.ui_session_cancelled)
    val openLabel = stringResource(R.string.events_row_open_a11y)
    val spoken = buildString {
        if (event.isCancelled) append(cancelledPrefix).append(", ")
        append("$startStr–$endStr: $title")
        event.location?.takeIf { it.isNotBlank() }?.let { append(", ").append(it) }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = ROW_MIN_HEIGHT)
            .eventCardChrome(shape, live = live)
            .clickable(role = Role.Button, onClick = onClick)
            // One spoken line for the card; the hint names what a double tap does.
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick(label = openLabel) {
                    onClick()
                    true
                }
            },
    ) {
        Box(Modifier.width(8.dp).fillMaxHeight().background(stripeColor))
        Row(
            Modifier.weight(1f).padding(Spacing.m),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            verticalAlignment = Alignment.Top,
        ) {
            TimeColumn(startStr, endStr)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                EventRowDetails(event = event, title = title, live = live)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Start time (semibold) over end time (muted); grows with the font instead of wrapping. */
@Composable
private fun TimeColumn(start: String, end: String) {
    val colors = studAppColors()
    Column(Modifier.widthIn(min = TIME_COLUMN_WIDTH), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Text(
            start,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.onBackground,
            softWrap = false,
        )
        Text(
            end,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            softWrap = false,
        )
    }
}

/** Title, cancelled mark, room, categories and the running pill of an event card. */
@Composable
private fun EventRowDetails(event: Event, title: String, live: Boolean) {
    val colors = studAppColors()
    Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
        color = colors.onBackground,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    // Icon, colour and word: the status never rests on colour alone.
    if (event.isCancelled) StudAppCancelledMark()
    event.location?.takeIf { it.isNotBlank() }?.let { loc ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.Place,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(Spacing.xxs))
            Text(
                loc,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (event.categories.isNotEmpty()) {
        Text(
            event.categories.joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (live) LivePill(Modifier.padding(top = Spacing.xs))
}

/** "Happening now" pill of a running session: brand capsule, white dot and word. */
@Composable
private fun LivePill(modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(CircleShape)
            .background(studAppColors().accent)
            .padding(horizontal = Spacing.s, vertical = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Icon(Icons.Default.Circle, contentDescription = null, tint = Color.White, modifier = Modifier.size(6.dp))
        Text(
            stringResource(R.string.event_detail_ongoing),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
    }
}

/**
 * Card chrome of the events screens, the twin of the iOS thin material card:
 * the page colour (a step lighter in dark mode), a hairline outline and a soft
 * shadow. A running session adds a brand wash and a brand outline.
 */
@Composable
internal fun Modifier.eventCardChrome(shape: Shape, live: Boolean = false): Modifier {
    val colors = studAppColors()
    val base = cardSurface(colors)
    val fill = if (live) lerp(base, colors.accent, LIVE_WASH) else base
    val outline = if (live) colors.accent.copy(alpha = 0.30f) else colors.onSurfaceVariant.copy(alpha = 0.18f)
    return this
        .shadow(elevation = 2.dp, shape = shape, ambientColor = SHADOW, spotColor = SHADOW)
        .clip(shape)
        .background(fill, shape)
        .border(if (live) 1.dp else 0.5.dp, outline, shape)
}

private fun cardSurface(colors: StudAppColors): Color =
    if (colors.isDark) colors.backgroundSecondary else colors.background

/** Share of brand colour in the wash of a running session (iOS 12 %). */
private const val LIVE_WASH = 0.12f

/** Shadow tint of the cards: black at a few percent, like the iOS card shadow. */
private val SHADOW = Color.Black.copy(alpha = 0.08f)
