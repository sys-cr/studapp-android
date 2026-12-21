// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

// ── Week timetable ───────────────────────────────────────────────────────────

// One hour row height – matches the iOS grid density (0.733 dp/min).
private val HOUR_HEIGHT = 44.dp

/**
 * Course id → Stud.IP group colour for the timetable blocks. Ambient rather than
 * threaded because the grid nests five composables deep and only the innermost
 * block needs it. Empty map = every block falls back to the id hash.
 */
internal val LocalCourseAccents = compositionLocalOf { emptyMap<String, Int?>() }

/**
 * Weekly template of recurring slots: Mon–Fri columns (plus Saturday/Sunday
 * when a slot falls there), 08–20 rows widened to fit every slot (see
 * [TimetableLayout]). Shows no dates – the slots repeat every week of the
 * selected semester. Today's weekday ([todayWeekday], 1 = Monday) gets a
 * header pill.
 */
@Composable
internal fun WeekTimetable(
    slots: List<ScheduleSlot>,
    todayWeekday: Int,
    onSlotClick: (ScheduleSlot) -> Unit = {},
    onSlotColor: (ScheduleSlot) -> Unit = {},
) {
    val colors = studAppColors()
    if (slots.isEmpty()) {
        StudAppEmptyState(
            icon = Icons.Default.EventAvailable,
            title = stringResource(R.string.events_week_empty_title),
            description = stringResource(R.string.events_week_empty_desc),
        )
        return
    }
    val labels = weekdayLabels()
    val weekdays = remember(slots) { TimetableLayout.weekdays(slots) }
    val hours = remember(slots) { TimetableLayout.visibleHours(slots) }
    val firstMinute = hours.first * 60
    val totalHeight = HOUR_HEIGHT * (hours.last - hours.first + 1)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomBarInset())) {
        Row(Modifier.fillMaxWidth().padding(start = 40.dp, bottom = Spacing.xs)) {
            weekdays.forEach { day ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    WeekdayHeaderLabel(label = labels[day - 1], isToday = day == todayWeekday)
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            // Time gutter
            Column(Modifier.width(40.dp).height(totalHeight)) {
                for (h in hours) {
                    Box(Modifier.height(HOUR_HEIGHT)) {
                        Text("$h", fontSize = 10.sp, color = colors.onSurfaceVariant)
                    }
                }
            }
            weekdays.forEach { weekday ->
                DayColumn(
                    slots = slots.filter { it.weekday == weekday },
                    firstMinute = firstMinute,
                    totalHeight = totalHeight,
                    modifier = Modifier.weight(1f),
                    onSlotClick = onSlotClick,
                    onSlotColor = onSlotColor,
                )
            }
        }
        Spacer(Modifier.height(Spacing.xxl))
    }
}

/** Weekday short label in the week grid header. Today is marked by a
 *  brand-filled pill with white text (not colour alone), mirroring iOS. */
@Composable
private fun WeekdayHeaderLabel(label: String, isToday: Boolean) {
    val colors = studAppColors()
    if (isToday) {
        Box(
            Modifier
                .clip(CircleShape)
                .background(colors.accent)
                .padding(horizontal = Spacing.s, vertical = 4.dp),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
    } else {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
        )
    }
}

/** Localised short names of all seven weekdays, Monday first. */
@Composable
private fun weekdayLabels() = listOf(
    stringResource(R.string.events_weekday_mon),
    stringResource(R.string.events_weekday_tue),
    stringResource(R.string.events_weekday_wed),
    stringResource(R.string.events_weekday_thu),
    stringResource(R.string.events_weekday_fri),
    stringResource(R.string.events_weekday_sat),
    stringResource(R.string.events_weekday_sun),
)

@Composable
private fun DayColumn(
    slots: List<ScheduleSlot>,
    firstMinute: Int,
    totalHeight: Dp,
    modifier: Modifier,
    onSlotClick: (ScheduleSlot) -> Unit = {},
    onSlotColor: (ScheduleSlot) -> Unit = {},
) {
    val lanes = remember(slots) { TimetableLayout.lanes(slots) }
    BoxWithConstraints(modifier.height(totalHeight).padding(horizontal = 1.dp)) {
        slots.forEach { slot ->
            val lane = lanes[slot.id] ?: TimetableLayout.Lane(0, 1)
            val laneWidth = maxWidth / lane.count
            ScheduleSlotBlock(
                slot = slot,
                firstMinute = firstMinute,
                modifier = Modifier.offset(x = laneWidth * lane.index).width(laneWidth),
                onSlotClick = onSlotClick,
                onSlotColor = onSlotColor,
            )
        }
    }
}

/** One positioned slot block inside a day column; [modifier] carries its lane. */
@Composable
private fun ScheduleSlotBlock(
    slot: ScheduleSlot,
    firstMinute: Int,
    modifier: Modifier,
    onSlotClick: (ScheduleSlot) -> Unit,
    onSlotColor: (ScheduleSlot) -> Unit = {},
) {
    val colors = studAppColors()
    val topMin = (slot.startMinutes - firstMinute).coerceAtLeast(0)
    val durMin = TimetableLayout.displayEnd(slot) - slot.startMinutes
    val top = HOUR_HEIGHT * (topMin / 60f)
    val h = HOUR_HEIGHT * (durMin / 60f)
    // Course-bound slots inherit the user's Stud.IP group colour, so the block
    // matches that course everywhere else (course list, home cards, files);
    // personal blocks and courses without a group colour fall back to the hash.
    val color = slot.courseId
        ?.let { colors.colorForCourse(LocalCourseAccents.current[it], it) }
        ?: colors.colorForCourseId(slot.id)
    val location = slot.location?.takeIf { it.isNotBlank() }
    val changeColorLabel = stringResource(R.string.events_color_menu)
    val lettering = colors.onCourseTone(color)
    Box(
        modifier
            .offset(y = top)
            .height(h)
            .clip(RoundedCornerShape(6.dp))
            // Lettering is black or white, whichever reads on the course tone.
            .background(color)
            .let { base ->
                // A block carries its course's colour, so a long press offers it
                // here as it does in the course list. Personal entries have no
                // course and keep the plain tap.
                val courseId = slot.courseId
                if (courseId == null) {
                    base.clickable(role = Role.Button) { onSlotClick(slot) }
                } else {
                    base.combinedClickable(
                        role = Role.Button,
                        onLongClickLabel = changeColorLabel,
                        onLongClick = { onSlotColor(slot) },
                        onClick = { onSlotClick(slot) },
                    )
                }
            }
            .padding(horizontal = 4.dp, vertical = 3.dp),
    ) {
        // The grid cannot grow sideways, so text inside a block scales with the
        // system font size only up to a point; the full title stays available
        // to TalkBack and in the course detail.
        val density = LocalDensity.current
        val capped = Density(density.density, density.fontScale.coerceAtMost(MAX_BLOCK_FONT_SCALE))
        CompositionLocalProvider(LocalDensity provides capped) {
            Column {
                Text(
                    text = slot.displayTitle,
                    fontSize = 12.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = lettering,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    // Narrow day columns: break long words at syllables with a hyphen
                    // instead of splitting them anywhere.
                    style = LocalTextStyle.current.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph),
                )
                // Location subtitle only when the block is tall enough to fit it
                // without crowding the title (mirrors iOS' height >= 44 gate).
                if (location != null && h >= 44.dp) {
                    Text(
                        text = location,
                        fontSize = 11.sp,
                        lineHeight = 12.sp,
                        color = lettering,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Upper bound for the system font scale inside timetable blocks. */
private const val MAX_BLOCK_FONT_SCALE = 1.3f
