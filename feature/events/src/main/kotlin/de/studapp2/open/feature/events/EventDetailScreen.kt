// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.EventPlace
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppCancelledMark
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppPlaces
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.htmlToPlainText
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.StudAppColors
import de.studapp2.open.ui.theme.studAppColors
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import de.studapp2.open.ui.R as UiR

/**
 * Detail view of a single event – mirror of the iOS event detail:
 * hero card with a (course-tappable) title, a metadata block
 * (time range + duration, location, status badge) and an optional
 * sanitized description card.
 */
@Composable
fun EventDetailScreen(
    event: Event,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenCourse: ((String) -> Unit)? = null,
    /** Rooms of the session from the site's places route; empty keeps the free-text room. */
    places: List<EventPlace> = emptyList(),
) {
    val titleTappable = event.courseId != null && onOpenCourse != null
    val now = System.currentTimeMillis() / 1000
    val ongoing = event.start <= now && now <= event.end && !event.isCancelled
    val past = event.end < now
    val defaultTitle = stringResource(R.string.events_default_title)

    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            StudAppBackButton(
                title = stringResource(R.string.event_detail_back),
                contentDescription = stringResource(R.string.event_detail_back),
                onClick = onBack,
                modifier = Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xs),
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = bottomBarInset())
                    .padding(Spacing.l),
            ) {
                EventHeroCard(
                    event = event,
                    titleTappable = titleTappable,
                    ongoing = ongoing,
                    past = past,
                    defaultTitle = defaultTitle,
                    onOpenCourse = onOpenCourse,
                    places = places,
                )
                EventDescriptionCard(description = event.description)
            }
        }
    }
}

/** Hero card: title row + time/duration + optional location + status badge. */
@Composable
private fun EventHeroCard(
    event: Event,
    titleTappable: Boolean,
    ongoing: Boolean,
    past: Boolean,
    defaultTitle: String,
    onOpenCourse: ((String) -> Unit)?,
    places: List<EventPlace>,
) {
    val colors = studAppColors()
    WidgetCard(Modifier.fillMaxWidth()) {
        Column {
            EventTitleRow(event, titleTappable, defaultTitle, onOpenCourse)
            Spacer(Modifier.size(Spacing.m))
            MetadataRow(
                icon = { Icon(Icons.Default.AccessTime, null, tint = colors.accent) },
                primary = timeRangeText(
                    event,
                    dateTime = rememberDateFormat(LocalizedDateFormat.Style.WEEKDAY_DATE_TIME),
                    timeOnly = rememberDateFormat(LocalizedDateFormat.Style.TIME),
                ),
                secondary = durationText(event),
            )
            if (places.isNotEmpty() || !event.location.isNullOrBlank()) {
                Spacer(Modifier.size(Spacing.s))
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.width(24.dp)) { Icon(Icons.Default.Place, null, tint = colors.accent) }
                    StudAppPlaces(
                        fallback = event.location,
                        places = places,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            event.categories.takeIf { it.isNotEmpty() }?.let { cats ->
                Spacer(Modifier.size(Spacing.s))
                MetadataRow(
                    icon = { Icon(Icons.AutoMirrored.Filled.Label, null, tint = colors.accent) },
                    primary = cats.joinToString(", "),
                    secondary = null,
                )
            }
            if (event.isCancelled) {
                Spacer(Modifier.size(Spacing.s))
                StudAppCancelledMark()
            } else if (ongoing || past) {
                Spacer(Modifier.size(Spacing.s))
                StatusBadge(ongoing = ongoing, colors = colors)
            }
        }
    }
}

/** Event title (tappable → course detail when applicable) with trailing chevron. */
@Composable
private fun EventTitleRow(
    event: Event,
    titleTappable: Boolean,
    defaultTitle: String,
    onOpenCourse: ((String) -> Unit)?,
) {
    val colors = studAppColors()
    val openCourseLabel = stringResource(UiR.string.ui_a11y_open_course)
    val titleMod = if (titleTappable) {
        Modifier.fillMaxWidth().clickable(
            onClickLabel = openCourseLabel,
            role = Role.Button,
        ) { event.courseId?.let { onOpenCourse?.invoke(it) } }
    } else {
        Modifier.fillMaxWidth()
    }
    Row(titleMod, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = event.displayTitle ?: defaultTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
            modifier = Modifier.weight(1f),
        )
        if (titleTappable) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.event_detail_open_course),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

/** Optional description card; renders nothing when the HTML description is blank. */
@Composable
private fun EventDescriptionCard(description: String?) {
    val colors = studAppColors()
    val desc = description
        ?.let { htmlToPlainText(it) }
        ?.takeIf { it.isNotBlank() }
        ?: return
    WidgetCard(Modifier.fillMaxWidth().padding(top = Spacing.l)) {
        SelectionContainer {
            Text(desc, style = MaterialTheme.typography.bodyMedium, color = colors.onBackground)
        }
    }
}

@Composable
private fun MetadataRow(
    icon: @Composable () -> Unit,
    primary: String,
    secondary: String?,
) {
    val colors = studAppColors()
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.width(24.dp)) { icon() }
        Column(Modifier.weight(1f)) {
            Text(primary, style = MaterialTheme.typography.bodyMedium, color = colors.onBackground)
            if (secondary != null) {
                Text(secondary, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StatusBadge(ongoing: Boolean, colors: StudAppColors) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ongoing) Icons.Default.Circle else Icons.Default.CheckCircle,
            contentDescription = null,
            tint = if (ongoing) colors.accent else colors.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.size(Spacing.xs))
        Text(
            stringResource(if (ongoing) R.string.event_detail_ongoing else R.string.event_detail_past),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (ongoing) colors.accentOnSoft else colors.onSurfaceVariant,
        )
    }
}

/** Localized short duration, e.g. "1 Std., 30 Min." / "1 hr, 30 min". */
private fun durationText(event: Event): String? {
    val minutes = ((event.end - event.start) / 60).toInt()
    if (minutes <= 0) return null
    val hours = minutes / 60
    val rest = minutes % 60
    val format = MeasureFormat.getInstance(Locale.getDefault(), MeasureFormat.FormatWidth.SHORT)
    return when {
        hours == 0 -> format.format(Measure(rest, MeasureUnit.MINUTE))
        rest == 0 -> format.format(Measure(hours, MeasureUnit.HOUR))
        else -> format.formatMeasures(Measure(hours, MeasureUnit.HOUR), Measure(rest, MeasureUnit.MINUTE))
    }
}

private fun timeRangeText(
    event: Event,
    dateTime: LocalizedDateFormat,
    timeOnly: LocalizedDateFormat,
): String {
    val zone = ZoneId.systemDefault()
    val sameDay = Instant.ofEpochSecond(event.start).atZone(zone).toLocalDate() ==
        Instant.ofEpochSecond(event.end).atZone(zone).toLocalDate()
    val end = if (sameDay) timeOnly else dateTime
    return "${dateTime.formatEpochSeconds(event.start)} – ${end.formatEpochSeconds(event.end)}"
}
