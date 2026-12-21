// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.format

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.studapp2.open.ui.R
import de.studapp2.open.ui.components.LocalNowMillis
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * When a session starts, in the words the overview and the course page use:
 * "happening now", a relative start today, or the day for later sessions.
 * Reads [LocalNowMillis], so tests can fix the clock.
 */
@Composable
fun sessionWhenText(startSeconds: Long, endSeconds: Long): String {
    val dayFmt = rememberDateFormat(LocalizedDateFormat.Style.SHORT_WEEKDAY_DAY_MONTH)
    val ongoing = stringResource(R.string.ui_session_ongoing)
    val now = LocalNowMillis.current()
    val start = startSeconds * MILLIS
    return when {
        start <= now && now < endSeconds * MILLIS -> ongoing
        !isSameDay(start, now) -> dayFmt.formatEpochMillis(start)
        else -> DateUtils.getRelativeTimeSpanString(
            start,
            now,
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString()
    }
}

/** Whether two instants fall on the same local calendar day. */
fun isSameDay(firstMillis: Long, secondMillis: Long): Boolean {
    val key = SimpleDateFormat("yyyyDDD", Locale.ROOT)
    return key.format(Date(firstMillis)) == key.format(Date(secondMillis))
}

private const val MILLIS = 1000L
