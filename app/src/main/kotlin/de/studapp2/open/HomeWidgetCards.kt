// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.splitNextSession
import de.studapp2.open.ui.components.FirstLineDot
import de.studapp2.open.ui.components.LocalNowMillis
import de.studapp2.open.ui.components.StudAppBlock
import de.studapp2.open.ui.components.StudAppNextUpEntry
import de.studapp2.open.ui.components.StudAppSessionRow
import de.studapp2.open.ui.components.rememberSessionLeadingWidth
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.isSameDay
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.format.sessionWhenText
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.StudAppColors
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** A block of short rows – announcements, messages, files – opening its list. */
@Composable
internal fun HomeWidget(
    title: String,
    emptyText: String,
    rows: List<HomeRowData>,
    onClick: () -> Unit,
    badge: String? = null,
) {
    StudAppBlock(title = title, badge = badge, onClick = onClick) {
        if (rows.isEmpty()) {
            EmptyLine(emptyText)
        } else {
            Column {
                rows.forEachIndexed { index, row ->
                    if (index > 0) HorizontalDivider(Modifier.padding(vertical = Spacing.s))
                    HomeRow(row)
                }
            }
        }
    }
}

/** "Current course": the course of the next session, else the first enrolled one. */
@Composable
internal fun CurrentCourseHomeWidget(
    course: Course?,
    onClick: () -> Unit,
) {
    val colors = studAppColors()
    StudAppBlock(title = stringResource(R.string.home_courses), onClick = onClick) {
        if (course == null) {
            EmptyLine(stringResource(R.string.home_courses_empty))
        } else {
            Row(verticalAlignment = Alignment.Top) {
                FirstLineDot(
                    colors.colorForCourse(course.colorGroup, course.id),
                    MaterialTheme.typography.bodyLarge.lineHeight,
                )
                Column(Modifier.weight(1f).padding(start = Spacing.m)) {
                    Text(
                        text = course.displayTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground,
                    )
                    course.subtitle?.takeIf { it.isNotBlank() }?.let {
                        Text(text = it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/**
 * Upcoming sessions in one block. The next session that takes place leads as
 * "next up" – when it starts, where it is – and the rest follow below a divider
 * with the course tone beside each title. Cancelled sessions carry their mark
 * and never lead.
 */
@Composable
internal fun TodayHomeWidget(
    events: List<Event>,
    courseColorGroups: Map<String, Int?>,
    onClick: () -> Unit,
) {
    val colors = studAppColors()
    val (next, others) = remember(events) { events.splitNextSession() }
    val toneOf: (Event) -> Color = { event -> colors.toneFor(event, courseColorGroups) }
    StudAppBlock(
        title = stringResource(R.string.home_today),
        emphasized = events.isNotEmpty(),
        onClick = onClick,
    ) {
        if (events.isEmpty()) {
            EmptyLine(stringResource(R.string.home_today_empty))
            return@StudAppBlock
        }
        val timeFmt = rememberDateFormat(LocalizedDateFormat.Style.TIME)
        val dayFmt = rememberDateFormat(LocalizedDateFormat.Style.SHORT_WEEKDAY_DAY_MONTH)
        val nowMs = LocalNowMillis.current()
        val labels = remember(others, timeFmt, dayFmt, nowMs) {
            others.map { event ->
                val startMs = event.start * MILLIS
                dayFmt.formatEpochMillis(startMs).takeUnless { isSameDay(startMs, nowMs) } to
                    timeFmt.formatEpochMillis(startMs)
            }
        }
        val leadingWidth = rememberSessionLeadingWidth(labels)
        Column {
            if (next != null) {
                StudAppNextUpEntry(
                    heading = stringResource(R.string.home_next_up),
                    whenText = sessionWhenText(next.start, next.end),
                    title = next.displayTitle.orEmpty(),
                    time = timeFmt.formatEpochMillis(next.start * MILLIS) + "–" +
                        timeFmt.formatEpochMillis(next.end * MILLIS),
                    place = next.location?.takeIf { it.isNotBlank() },
                    tone = toneOf(next),
                )
            }
            others.forEachIndexed { index, event ->
                if (next != null || index > 0) HorizontalDivider(Modifier.padding(vertical = Spacing.m))
                val (day, time) = labels[index]
                StudAppSessionRow(
                    day = day,
                    time = time,
                    title = event.displayTitle.orEmpty(),
                    place = event.location?.takeIf { it.isNotBlank() },
                    tone = toneOf(event),
                    cancelled = event.isCancelled,
                    leadingWidth = leadingWidth,
                )
            }
        }
    }
}

private fun StudAppColors.toneFor(event: Event, groups: Map<String, Int?>): Color {
    val course = event.courseId ?: return accent
    return colorForCourse(groups[course], course)
}

@Composable
private fun EmptyLine(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = studAppColors().onSurfaceVariant)
}

@Composable
private fun HomeRow(data: HomeRowData) {
    val colors = studAppColors()
    val openLabel = stringResource(UiR.string.ui_a11y_open)
    val click = data.onRowClick
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                if (click != null) {
                    Modifier.clickable(onClickLabel = openLabel, role = Role.Button, onClick = click)
                } else {
                    Modifier
                },
            ),
    ) {
        Text(
            text = data.primary,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (data.bold) FontWeight.Bold else FontWeight.Normal,
            color = colors.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (data.secondary != null) {
            Text(
                text = data.secondary,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A single data row shown inside a home block. */
internal data class HomeRowData(
    val primary: String,
    val secondary: String? = null,
    val bold: Boolean = false,
    val onRowClick: (() -> Unit)? = null,
)

private const val MILLIS = 1000L
