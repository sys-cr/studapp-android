// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.Event
import de.studapp2.open.ui.components.LocalNowMillis
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.components.StudAppSessionRow
import de.studapp2.open.ui.components.rememberSessionLeadingWidth
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Full per-course schedule plan – a push view listing every known session of the
 * course (mirrors the iOS CourseSchedulePlanView). Sessions are grouped chronologically;
 * past sessions are dimmed.
 */
@Composable
internal fun CourseSchedulePlanScreen(
    events: List<Event>,
    tone: Color,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    val timeFmt = rememberDateFormat(LocalizedDateFormat.Style.TIME)
    val dayFmt = rememberDateFormat(LocalizedDateFormat.Style.SHORT_WEEKDAY_NUMERIC_DATE)
    val now = LocalNowMillis.current() / 1000
    val sorted = remember(events) { events.sortedBy { it.start } }
    val labels = remember(sorted, timeFmt, dayFmt) {
        sorted.map { dayFmt.formatEpochSeconds(it.start) to timeFmt.formatEpochSeconds(it.start) }
    }
    val leadingWidth = rememberSessionLeadingWidth(labels)
    CoursePage(title = stringResource(R.string.course_schedule_plan_title), onBack = onBack, modifier = modifier) {
        if (sorted.isEmpty()) {
            Text(
                text = stringResource(R.string.course_schedule_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        } else {
            StudAppRimSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Spacing.l)) {
                    sorted.forEachIndexed { index, event ->
                        if (index > 0) HorizontalDivider(Modifier.padding(vertical = Spacing.m))
                        StudAppSessionRow(
                            day = labels[index].first,
                            time = labels[index].second,
                            title = event.displayTitle.orEmpty(),
                            place = event.location?.takeIf { it.isNotBlank() },
                            // Past sessions step back.
                            tone = if (event.end < now) colors.separator else tone,
                            cancelled = event.isCancelled,
                            leadingWidth = leadingWidth,
                        )
                    }
                }
            }
        }
    }
}
