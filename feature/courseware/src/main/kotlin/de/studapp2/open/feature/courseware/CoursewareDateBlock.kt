// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import android.icu.text.DateFormat
import android.icu.text.RelativeDateTimeFormatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.courseware.CoursewareBlock
import de.studapp2.open.ui.components.LocalNowMillis
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import java.util.Locale
import kotlin.math.abs

/**
 * A date block: weekday, day, month, year and time in words; a countdown
 * puts a static "in 3 days" above it, with no running clock.
 */
@Composable
internal fun CoursewareDateBlock(block: CoursewareBlock.Date) {
    val colors = studAppColors()
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val date = DateFormat.getInstanceForSkeleton(DATE_SKELETON, locale).format(java.util.Date(block.epochMillis))
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Icon(
            Icons.Outlined.CalendarMonth,
            contentDescription = null,
            tint = colors.onBackground,
            modifier = Modifier.padding(top = 2.dp).size(20.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (block.countdown) {
                Text(
                    relativeTime(block.epochMillis, LocalNowMillis.current(), locale),
                    style = CoursewareType.headline,
                    color = colors.onBackground,
                )
                Text(date, style = CoursewareType.subheadline, color = colors.onSurfaceVariant)
            } else {
                Text(date, style = CoursewareType.headline, color = colors.onBackground)
            }
        }
    }
}

/** Weekday, day, month and year in words, then the time, in the order of the locale. */
private const val DATE_SKELETON = "EEEEdMMMMyjmm"

/** "in 3 days" or "2 months ago": the largest whole unit, as the iOS relative formatter words it. */
internal fun relativeTime(target: Long, now: Long, locale: Locale): String {
    val formatter = RelativeDateTimeFormatter.getInstance(locale)
    val step = relativeStep(target - now) ?: return formatter.format(
        RelativeDateTimeFormatter.Direction.PLAIN,
        RelativeDateTimeFormatter.AbsoluteUnit.NOW,
    )
    val direction = if (step.future) {
        RelativeDateTimeFormatter.Direction.NEXT
    } else {
        RelativeDateTimeFormatter.Direction.LAST
    }
    return formatter.format(step.quantity.toDouble(), direction, step.unit.icu)
}

/** The units a relative time is counted in, largest first. */
internal enum class RelativeUnit(val millis: Long) {
    Years(365 * DAY),
    Months(30 * DAY),
    Weeks(7 * DAY),
    Days(DAY),
    Hours(HOUR),
    Minutes(MINUTE),
    Seconds(SECOND),
    ;

    val icu: RelativeDateTimeFormatter.RelativeUnit
        get() = when (this) {
            Years -> RelativeDateTimeFormatter.RelativeUnit.YEARS
            Months -> RelativeDateTimeFormatter.RelativeUnit.MONTHS
            Weeks -> RelativeDateTimeFormatter.RelativeUnit.WEEKS
            Days -> RelativeDateTimeFormatter.RelativeUnit.DAYS
            Hours -> RelativeDateTimeFormatter.RelativeUnit.HOURS
            Minutes -> RelativeDateTimeFormatter.RelativeUnit.MINUTES
            Seconds -> RelativeDateTimeFormatter.RelativeUnit.SECONDS
        }
}

/** How far [difference] (target minus now) reaches: whole units of the largest one that fits, null under a second. */
internal class RelativeStep(val unit: RelativeUnit, val quantity: Long, val future: Boolean)

internal fun relativeStep(difference: Long): RelativeStep? {
    val distance = abs(difference)
    val unit = RelativeUnit.entries.firstOrNull { distance >= it.millis } ?: return null
    return RelativeStep(unit, distance / unit.millis, difference >= 0)
}

private const val SECOND = 1_000L
private const val MINUTE = 60 * SECOND
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR
