// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.ui.components.StudAppIcon
import de.studapp2.open.ui.components.StudAppSymbol
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import java.time.DayOfWeek
import java.time.format.TextStyle

// ── Week timetable ───────────────────────────────────────────────────────────

// One hour row height: the iOS grid density (0.733 dp/min).
private val HOUR_HEIGHT = 44.dp

/** Width of the hour column on the left (iOS 44 pt). */
private val TIME_GUTTER_WIDTH = 44.dp

/** Height of the weekday header row (iOS 56 pt). */
private val WEEKDAY_HEADER_HEIGHT = 56.dp

/** Gap between a block and its column edge, so neighbouring days keep a visible seam. */
private val BLOCK_INSET = 2.dp

/** Inner padding of a block's text. */
private val BLOCK_PADDING = 6.dp

/** Smallest drawn block, so a short office hour is still visible (iOS 26 pt). */
private val BLOCK_MIN_HEIGHT = 26.dp

/**
 * Course id → Stud.IP group colour for the timetable blocks. Ambient rather than
 * threaded because the grid nests five composables deep and only the innermost
 * block needs it. Empty map = every block falls back to the id hash.
 */
internal val LocalCourseAccents = compositionLocalOf { emptyMap<String, Int?>() }

/**
 * Weekly template of recurring slots (iOS `ScheduleWeekView`): the weekday row
 * stays on top, the hour grid scrolls below it. Mon–Fri columns (plus
 * Saturday/Sunday when a slot falls there), 08–20 rows widened to fit every
 * slot (see [TimetableLayout]). No dates and no week paging: the slots repeat
 * every week of the selected semester. Today's weekday ([todayWeekday],
 * 1 = Monday) gets a filled pill.
 */
@Composable
internal fun WeekTimetable(
    slots: List<ScheduleSlot>,
    todayWeekday: Int,
    status: ScheduleStatus = ScheduleStatus.READY,
    onSlotClick: (ScheduleSlot) -> Unit = {},
    onSlotColor: (ScheduleSlot) -> Unit = {},
) {
    val weekdays = remember(slots) { TimetableLayout.weekdays(slots) }
    Column(Modifier.fillMaxSize().background(studAppColors().background)) {
        WeekdayHeaderRow(weekdays, todayWeekday)
        HorizontalDivider(color = studAppColors().separator)
        when {
            slots.isNotEmpty() -> TimeGrid(slots, weekdays, onSlotClick, onSlotColor)
            status == ScheduleStatus.LOADING -> TimetableLoading()
            status == ScheduleStatus.FAILED -> TimetablePlaceholder(
                icon = { TimetableErrorIcon() },
                title = stringResource(R.string.events_week_error_title),
                body = stringResource(R.string.events_week_error_body),
            )
            else -> TimetablePlaceholder(
                icon = { TimetableEmptyIcon() },
                title = stringResource(R.string.events_week_empty_title),
                body = stringResource(R.string.events_week_empty_desc),
            )
        }
    }
}

/** Weekday short names over the day columns, behind a spacer as wide as the hour column. */
@Composable
private fun WeekdayHeaderRow(weekdays: List<Int>, todayWeekday: Int) {
    val labels = weekdayLabels()
    Row(Modifier.fillMaxWidth().height(WEEKDAY_HEADER_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(TIME_GUTTER_WIDTH))
        weekdays.forEach { day ->
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).semantics { heading() },
                contentAlignment = Alignment.Center,
            ) {
                WeekdayHeaderLabel(label = labels[day - 1], isToday = day == todayWeekday)
            }
        }
    }
}

/** The scrolling hour grid: hour labels, hairlines and the day columns with their blocks. */
@Composable
private fun TimeGrid(
    slots: List<ScheduleSlot>,
    weekdays: List<Int>,
    onSlotClick: (ScheduleSlot) -> Unit,
    onSlotColor: (ScheduleSlot) -> Unit,
) {
    val colors = studAppColors()
    val hours = remember(slots) { TimetableLayout.visibleHours(slots) }
    val firstMinute = hours.first * 60
    val totalHeight = HOUR_HEIGHT * (hours.last - hours.first + 1)
    val hairline = colors.separator.copy(alpha = 0.5f)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomBarInset())) {
        Row(Modifier.fillMaxWidth().height(totalHeight)) {
            Column(Modifier.width(TIME_GUTTER_WIDTH).clearAndSetSemantics {}) {
                for (h in hours) {
                    Box(Modifier.height(HOUR_HEIGHT).fillMaxWidth().padding(end = Spacing.xs), Alignment.TopEnd) {
                        Text(
                            "%02d".format(h),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            Box(
                Modifier.weight(1f).fillMaxHeight().drawBehind {
                    val step = HOUR_HEIGHT.toPx()
                    for (i in 0..hours.count()) {
                        drawLine(hairline, Offset(0f, i * step), Offset(size.width, i * step), strokeWidth = 1f)
                    }
                    val column = size.width / weekdays.size
                    for (i in 1 until weekdays.size) {
                        drawLine(hairline, Offset(i * column, 0f), Offset(i * column, size.height), strokeWidth = 1f)
                    }
                },
            ) {
                Row(Modifier.fillMaxSize()) {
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
            }
        }
        Spacer(Modifier.height(Spacing.xxl))
    }
}

/** Spinner in the middle while the semester's timetable loads. */
@Composable
private fun TimetableLoading() {
    val label = stringResource(R.string.events_week_loading_a11y)
    Box(Modifier.fillMaxSize().semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        // An endless spinner never settles, so previews and snapshots draw a still arc.
        if (LocalInspectionMode.current) {
            CircularProgressIndicator(progress = { 0.7f }, color = studAppColors().accent)
        } else {
            CircularProgressIndicator(color = studAppColors().accent)
        }
    }
}

/** Centred icon, headline and explanation (the iOS timetable placeholders). */
@Composable
private fun TimetablePlaceholder(icon: @Composable () -> Unit, title: String, body: String) {
    val colors = studAppColors()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.l, vertical = Spacing.xl)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.CenterVertically),
    ) {
        icon()
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            body,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** The Stud.IP timetable glyph of the tab bar, muted. */
@Composable
private fun TimetableEmptyIcon() {
    StudAppIcon(
        symbol = StudAppSymbol.Schedule,
        contentDescription = null,
        size = 44.dp,
        tint = studAppColors().onSurfaceVariant,
    )
}

@Composable
private fun TimetableErrorIcon() {
    Icon(
        Icons.Outlined.WarningAmber,
        contentDescription = null,
        tint = studAppColors().dangerOnSurface,
        modifier = Modifier.size(36.dp),
    )
}

/** Weekday short label in the week grid header. Today is marked by a
 *  brand-filled pill with white text (not colour alone), mirroring iOS. */
@Composable
private fun WeekdayHeaderLabel(label: String, isToday: Boolean) {
    val colors = studAppColors()
    Text(
        label,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = if (isToday) Color.White else colors.onBackground,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (isToday) colors.accent else Color.Transparent)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics { if (isToday) selected = true },
    )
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
    BoxWithConstraints(modifier.height(totalHeight)) {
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
    val h = maxOf(BLOCK_MIN_HEIGHT, HOUR_HEIGHT * (durMin / 60f))
    val color = colors.slotTone(slot, LocalCourseAccents.current)
    val location = slot.location?.takeIf { it.isNotBlank() }
    val changeColorLabel = stringResource(R.string.events_color_menu)
    // The grid shows day and time by place only, so the block says them.
    val spoken = stringResource(
        R.string.events_slot_a11y,
        DayOfWeek.of(slot.weekday).getDisplayName(TextStyle.FULL_STANDALONE, LocalConfiguration.current.locales[0]),
        slot.timeRange(rememberDateFormat(LocalizedDateFormat.Style.TIME)),
        listOfNotNull(slot.displayTitle, location).joinToString(", "),
    )
    val lettering = colors.onCourseTone(color)
    Box(
        modifier
            .offset(y = top)
            .padding(start = BLOCK_INSET, end = BLOCK_INSET)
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
            .padding(BLOCK_PADDING),
    ) {
        // The grid cannot grow sideways, so text inside a block scales with the
        // system font size only up to a point; the full title stays available
        // to TalkBack and in the course detail.
        val density = LocalDensity.current
        val capped = Density(density.density, density.fontScale.coerceAtMost(MAX_BLOCK_FONT_SCALE))
        CompositionLocalProvider(LocalDensity provides capped) {
            Column(
                Modifier.clearAndSetSemantics { contentDescription = spoken },
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = slot.displayTitle,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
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
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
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
