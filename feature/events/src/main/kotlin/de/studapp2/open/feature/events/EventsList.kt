// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Event
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppCancelledMark
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import de.studapp2.open.ui.R as UiR

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun ListMode(state: EventsUiState, onRefresh: () -> Unit, jumpTrigger: Int, onEventClick: (Event) -> Unit) {
    val listState = rememberLazyListState()
    val events = (state as? EventsUiState.Loaded)?.events ?: emptyList()
    val sections = remember(events) {
        val zone = ZoneId.systemDefault()
        groupEventsByDay(events, LocalDate.now(zone), zone)
    }
    // "Jump to today": scroll to the today/next-upcoming section header. The flat
    // index is 1 header + N events per preceding section.
    LaunchedEffect(jumpTrigger) {
        if (jumpTrigger > 0 && sections.isNotEmpty()) {
            listState.animateScrollToItem(jumpTargetIndex(sections, System.currentTimeMillis() / 1000))
        }
    }
    PullToRefreshBox(
        isRefreshing = state is EventsUiState.Loading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        when (state) {
            is EventsUiState.Loading -> LoadingView()
            is EventsUiState.Error -> StudAppErrorState(
                title = stringResource(R.string.events_error_title),
                message = stringResource(R.string.events_error_message),
                retryLabel = stringResource(R.string.events_retry),
                onRetry = onRefresh,
            )
            is EventsUiState.Loaded -> {
                if (state.events.isEmpty()) {
                    StudAppEmptyState(
                        icon = Icons.Default.EventAvailable,
                        title = stringResource(R.string.events_empty_title),
                        description = stringResource(R.string.events_empty_desc),
                    )
                } else {
                    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = bottomBarPadding()) {
                        sections.forEach { section ->
                            stickyHeader(key = "h-${section.dayKey}") { EventDayHeader(section) }
                            items(section.events, key = { "${it.id}-${it.start}" }) { event ->
                                EventListRow(event, onClick = { onEventClick(event) })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Sticky day-section header. Today = brand accent + bold + dot (3-channel signal);
 *  other days = subdued. Right side shows the full weekday + date. */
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
        DayBucket.OTHER -> date.dayOfWeek.getDisplayName(
            TextStyle.FULL,
            LocalConfiguration.current.locales[0],
        )
    }
    val fullDate = rememberDateFormat(LocalizedDateFormat.Style.WEEKDAY_DAY_MONTH).format(date)
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.background)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isToday) {
            Box(
                Modifier
                    .width(8.dp)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(colors.accent),
            )
            Spacer(Modifier.width(Spacing.s))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (isToday) colors.accentOnSoft else colors.onBackground,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = fullDate,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
    }
}

/**
 * Single event card – mirrors the iOS EventListRow: an 8dp course-colour left
 * stripe (brand for ongoing/global), a fixed time column (start bold / end muted),
 * the title, a location line with a pin glyph, a "Now" pill for ongoing events,
 * and a trailing chevron. Ongoing events get a brand-tinted card + border.
 */
@Composable
private fun EventListRow(event: Event, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    val colors = studAppColors()
    val timeFmt = rememberDateFormat(LocalizedDateFormat.Style.TIME)
    val startStr = timeFmt.formatEpochSeconds(event.start)
    val endStr = timeFmt.formatEpochSeconds(event.end)
    val defaultTitle = stringResource(R.string.events_default_title)
    // A cancelled session never shows as running.
    val ongoing = event.isOngoing(System.currentTimeMillis() / 1000) && !event.isCancelled
    val stripeColor = when {
        ongoing -> colors.accent
        // The course's colour group, like everywhere else in the app.
        !event.courseId.isNullOrEmpty() -> event.courseId!!.let {
            colors.colorForCourse(LocalCourseAccents.current[it], it)
        }
        else -> colors.accent
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .clip(RoundedCornerShape(Spacing.m))
            .background(if (ongoing) colors.accentSoft.copy(alpha = 0.35f) else colors.backgroundSecondary)
            .then(
                if (ongoing) {
                    Modifier.border(1.dp, colors.accent.copy(alpha = 0.30f), RoundedCornerShape(Spacing.m))
                } else {
                    Modifier
                },
            )
            .clickable(
                onClickLabel = stringResource(UiR.string.ui_a11y_open),
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "$startStr–$endStr, ${event.displayTitle ?: defaultTitle}" },
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(8.dp).height(72.dp).background(stripeColor))
        Row(
            Modifier.weight(1f).padding(Spacing.m),
            verticalAlignment = Alignment.Top,
        ) {
            // Grows with the font scale instead of wrapping the time digit by digit.
            Column(Modifier.widthIn(min = 52.dp)) {
                Text(
                    startStr,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground,
                    softWrap = false,
                )
                Text(
                    endStr,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    softWrap = false,
                )
            }
            Spacer(Modifier.width(Spacing.s))
            Column(Modifier.weight(1f)) {
                EventRowDetails(event = event, ongoing = ongoing, defaultTitle = defaultTitle)
            }
            Spacer(Modifier.width(Spacing.s))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
    }
}

/** Title + optional tappable location + "Now" pill for an event card. */
@Composable
private fun EventRowDetails(event: Event, ongoing: Boolean, defaultTitle: String) {
    val colors = studAppColors()
    Text(
        text = event.displayTitle ?: defaultTitle,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = colors.onBackground,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    // Icon, colour and word – the status never rests on colour alone.
    if (event.isCancelled) StudAppCancelledMark(Modifier.padding(top = 2.dp))
    event.location?.takeIf { it.isNotBlank() }?.let { loc ->
        val context = LocalContext.current
        Row(
            Modifier.padding(top = 2.dp).clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.events_open_in_maps_a11y),
            ) { openInMaps(context, loc) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Place,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.width(14.dp).height(14.dp),
            )
            Spacer(Modifier.width(2.dp))
            Text(
                loc,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (ongoing) {
        Box(
            Modifier
                .padding(top = Spacing.xs)
                .clip(CircleShape)
                .background(colors.accent)
                .padding(horizontal = Spacing.s, vertical = 2.dp),
        ) {
            Text(
                stringResource(R.string.events_now),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
    }
}

/** Opens a free-text location query in the system maps app (geo: URI). */
private fun openInMaps(context: Context, location: String) {
    runCatching {
        val uri = Uri.parse("geo:0,0?q=" + Uri.encode(location))
        val intent = Intent(Intent.ACTION_VIEW, uri)
        context.startActivity(intent)
    }
}
