// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberRange
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.ui.components.LocalNowMillis
import de.studapp2.open.ui.components.blubber.BlubberChannelKind
import de.studapp2.open.ui.theme.studAppColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** How the list draws a kind of channel. */
internal val BlubberContextType.kind: BlubberChannelKind
    get() = when (this) {
        BlubberContextType.PRIVATE -> BlubberChannelKind.PrivateChat
        BlubberContextType.COURSE -> BlubberChannelKind.Course
        BlubberContextType.INSTITUTE -> BlubberChannelKind.Institute
        BlubberContextType.PUBLIC -> BlubberChannelKind.Stream
    }

/** Short tag under a channel name. */
@Composable
internal fun BlubberContextType.kindLabel(): String = stringResource(
    when (this) {
        BlubberContextType.PRIVATE -> R.string.blubber_kind_private
        BlubberContextType.COURSE -> R.string.blubber_kind_course
        BlubberContextType.INSTITUTE -> R.string.blubber_kind_institute
        BlubberContextType.PUBLIC -> R.string.blubber_kind_public
    },
)

/** Section title of the conversation list. */
@Composable
internal fun BlubberContextType.sectionTitle(): String = stringResource(
    when (this) {
        BlubberContextType.PRIVATE -> R.string.blubber_section_private
        BlubberContextType.COURSE -> R.string.blubber_section_course
        BlubberContextType.INSTITUTE -> R.string.blubber_section_institute
        BlubberContextType.PUBLIC -> R.string.blubber_section_public
    },
)

/** Second header line, spelling out who can read the channels below. */
@Composable
internal fun BlubberContextType.sectionNote(): String? = when (this) {
    BlubberContextType.PUBLIC -> stringResource(R.string.blubber_section_public_note)
    else -> null
}

/** The one institution-wide stream carries its own name, not Stud.IP's. */
@Composable
internal fun BlubberThread.displayName(): String {
    val isGlobalStream = id == BlubberThread.GLOBAL_STREAM_ID
    return if (isGlobalStream) stringResource(R.string.blubber_global_stream) else name
}

/** "N unread messages", for screen readers. */
@Composable
internal fun unreadLabel(count: Int): String = pluralStringResource(R.plurals.blubber_unread_a11y, count, count)

/** "N new messages", for the marker between read and unread. */
@Composable
internal fun unreadDividerLabel(count: Int): String = pluralStringResource(
    R.plurals.blubber_unread_divider,
    count,
    count,
)

/** Time of a message, in the reader's own locale. */
@Composable
internal fun timeText(epochSeconds: Long): String = remembering(epochSeconds, TIME_FORMATTER)

/**
 * How long ago something happened, in the app's usual abbreviated wording –
 * the conversation list has no room for a full date next to a channel name.
 */
@Composable
internal fun relativeTimeText(epochSeconds: Long): String {
    LocalConfiguration.current
    val now = LocalNowMillis.current()
    return DateUtils.getRelativeTimeSpanString(
        epochSeconds * MILLIS_PER_SECOND,
        now,
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()
}

/** Day and time of a message, used where a date alone would be ambiguous. */
@Composable
internal fun dateTimeText(epochSeconds: Long): String = remembering(epochSeconds, DATE_TIME_FORMATTER)

/** The period a gap row stands for. */
@Composable
internal fun periodText(range: BlubberRange): String {
    val from = remembering(range.from, DATE_FORMATTER)
    val to = remembering(range.to, DATE_FORMATTER)
    return "$from – $to"
}

@Composable
private fun remembering(epochSeconds: Long, formatter: DateTimeFormatter): String {
    // Reading the configuration ties the formatted text to the locale, so a
    // language change re-renders it instead of keeping the old wording.
    LocalConfiguration.current
    return formatter.withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(epochSeconds))
}

/** The tint a channel of this kind is drawn with, unless a course overrides it. */
@Composable
internal fun defaultTint(kind: BlubberChannelKind): Color = with(studAppColors()) {
    when (kind) {
        BlubberChannelKind.PrivateChat -> accent
        BlubberChannelKind.Course -> info
        BlubberChannelKind.Institute -> warning
        BlubberChannelKind.Stream -> success
    }
}

private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val DATE_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

private const val MILLIS_PER_SECOND = 1_000L
