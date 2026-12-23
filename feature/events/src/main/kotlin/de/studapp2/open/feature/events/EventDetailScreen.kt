// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.EventPlace
import de.studapp2.open.ui.components.LocalNowMillis
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppCancelledMark
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppPlaces
import de.studapp2.open.ui.components.StudAppRichText
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.htmlToPlainText
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import java.time.Instant
import java.time.ZoneId
import de.studapp2.open.ui.R as UiR

/** Corner radius of the detail cards (iOS 16 pt). */
private val DETAIL_CARD_RADIUS = 16.dp

/** Width of the icon column of the metadata rows (iOS 20 pt). */
private val META_ICON_WIDTH = 20.dp

/**
 * Detail of one event, the twin of the iOS `EventDetailView`: a bar with the
 * way back to the list, a hero card with the title (a link to the course when
 * there is one), time and duration, room, categories and the status, and a
 * card with the description when there is one.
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
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            StudAppMainNavBar(
                title = stringResource(R.string.event_detail_title),
                leading = {
                    StudAppBackButton(
                        title = stringResource(R.string.event_detail_back),
                        contentDescription = stringResource(R.string.event_detail_back_a11y),
                        onClick = onBack,
                    )
                },
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = bottomBarInset())
                    .padding(Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.l),
            ) {
                EventHeroCard(event = event, onOpenCourse = onOpenCourse, places = places)
                EventDescriptionCard(description = event.description)
            }
        }
    }
}

/** Hero card: title, then the metadata block. */
@Composable
private fun EventHeroCard(event: Event, onOpenCourse: ((String) -> Unit)?, places: List<EventPlace>) {
    val colors = studAppColors()
    val now = LocalNowMillis.current() / 1000
    Column(
        Modifier
            .fillMaxWidth()
            .eventCardChrome(RoundedCornerShape(DETAIL_CARD_RADIUS))
            .padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        EventTitle(event, onOpenCourse)
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            MetadataRow(
                icon = Icons.Outlined.AccessTime,
                primary = timeRangeText(event),
                secondary = durationText(event),
            )
            if (places.isNotEmpty() || !event.location.isNullOrBlank()) {
                // The room may be a menu (map, room finder), so it is not a plain metadata row.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MetaIcon(Icons.Default.Place, topInset = 0.dp)
                    StudAppPlaces(
                        fallback = event.location,
                        places = places,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (event.categories.isNotEmpty()) {
                MetadataRow(icon = Icons.Outlined.Sell, primary = event.categories.joinToString(", "), secondary = null)
            }
            when {
                event.isCancelled -> StudAppCancelledMark()
                event.start <= now && now <= event.end -> StatusCapsule(ongoing = true)
                event.end < now -> StatusCapsule(ongoing = false)
            }
        }
    }
}

/** Title in 22 sp bold; with a course behind it a button with a chevron that opens the course. */
@Composable
private fun EventTitle(event: Event, onOpenCourse: ((String) -> Unit)?) {
    val colors = studAppColors()
    val courseId = event.courseId
    val title = event.displayTitle ?: stringResource(R.string.events_default_title)
    val base = Modifier.fillMaxWidth().semantics { heading() }
    val modifier = if (courseId != null && onOpenCourse != null) {
        base.clickable(onClickLabel = stringResource(UiR.string.ui_a11y_open_course), role = Role.Button) {
            onOpenCourse(courseId)
        }
    } else {
        base
    }
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
            maxLines = 4,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (courseId != null && onOpenCourse != null) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Description card, rendered from the sanitised HTML; nothing when the description is blank. */
@Composable
private fun EventDescriptionCard(description: String?) {
    val colors = studAppColors()
    val html = description?.takeIf { htmlToPlainText(it).isNotBlank() } ?: return
    val label = stringResource(R.string.event_detail_description_a11y)
    SelectionContainer(
        Modifier
            .fillMaxWidth()
            .eventCardChrome(RoundedCornerShape(DETAIL_CARD_RADIUS))
            .padding(Spacing.l)
            .semantics { contentDescription = label },
    ) {
        StudAppRichText(
            html = html,
            style = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground),
            linkColor = colors.accent,
        )
    }
}

@Composable
private fun MetaIcon(icon: ImageVector, topInset: Dp = 2.dp) {
    Box(Modifier.width(META_ICON_WIDTH).padding(top = topInset), contentAlignment = Alignment.TopCenter) {
        Icon(icon, contentDescription = null, tint = studAppColors().accent, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun MetadataRow(icon: ImageVector, primary: String, secondary: String?) {
    val colors = studAppColors()
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        MetaIcon(icon)
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(primary, style = MaterialTheme.typography.bodySmall, color = colors.onBackground)
            if (secondary != null) {
                Text(secondary, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
        }
    }
}

/**
 * Status capsule: "happening now" in green, "already past" in grey; icon,
 * word and tint together, never colour alone.
 */
@Composable
private fun StatusCapsule(ongoing: Boolean) {
    val colors = studAppColors()
    val tint = if (ongoing) lerp(colors.success, colors.onBackground, SUCCESS_TEXT_DARKEN) else colors.onSurfaceVariant
    val fill = (if (ongoing) colors.success else colors.onSurfaceVariant).copy(alpha = 0.16f)
    Row(
        Modifier
            .background(fill, CircleShape)
            .padding(horizontal = Spacing.s, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Icon(
            if (ongoing) Icons.Default.Circle else Icons.Default.CheckCircle,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(if (ongoing) 10.dp else 14.dp),
        )
        Text(
            stringResource(if (ongoing) R.string.event_detail_ongoing else R.string.event_detail_past),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tint,
        )
    }
}

/** How far the green of the running capsule's text leans to the text colour, for contrast on its wash. */
private const val SUCCESS_TEXT_DARKEN = 0.35f

/** Duration as on iOS: "45 Minuten", "2 Stunden", "1 h 30 min". */
@Composable
private fun durationText(event: Event): String? {
    val minutes = ((event.end - event.start) / 60).toInt()
    if (minutes <= 0) return null
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0 -> pluralStringResource(R.plurals.event_detail_duration_minutes, rest, rest)
        rest == 0 -> pluralStringResource(R.plurals.event_detail_duration_hours, hours, hours)
        else -> stringResource(R.string.event_detail_duration_hours_minutes, hours, rest)
    }
}

/** "Thursday, September 10, 2026 at 10:15 AM to 11:45 AM"; the end gets its date when it is another day. */
@Composable
private fun timeRangeText(event: Event): String {
    val dateTime = rememberDateFormat(LocalizedDateFormat.Style.FULL_DATE_TIME)
    val timeOnly = rememberDateFormat(LocalizedDateFormat.Style.TIME)
    val zone = ZoneId.systemDefault()
    val sameDay = Instant.ofEpochSecond(event.start).atZone(zone).toLocalDate() ==
        Instant.ofEpochSecond(event.end).atZone(zone).toLocalDate()
    val end = if (sameDay) timeOnly else dateTime
    return stringResource(
        R.string.event_detail_time_range,
        dateTime.formatEpochSeconds(event.start),
        end.formatEpochSeconds(event.end),
    )
}
