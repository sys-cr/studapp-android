// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.format

import android.icu.text.DateFormat
import android.icu.util.ULocale
import android.text.format.DateFormat.is24HourFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/**
 * User-visible date and time text in the order and separators of the given
 * locale, on the clock the device shows (12 or 24 hours). Machine formats (API
 * timestamps, day keys) do not belong here.
 *
 * Not thread-safe: create one per composable (see [rememberDateFormat]) or per call.
 */
class LocalizedDateFormat private constructor(private val format: DateFormat) {

    /** Formats an instant given in epoch seconds in the device time zone. */
    fun formatEpochSeconds(epochSeconds: Long): String = formatEpochMillis(epochSeconds * MILLIS_PER_SECOND)

    /** Formats an instant given in epoch milliseconds in the device time zone. */
    fun formatEpochMillis(epochMillis: Long): String = format.format(Date(epochMillis))

    /** Formats [date] as the start of that day in the device time zone. */
    fun format(date: LocalDate): String {
        val startOfDay = date.atStartOfDay(ZoneId.systemDefault())
        return formatEpochMillis(startOfDay.toInstant().toEpochMilli())
    }

    /** The shapes the app shows; each maps to a locale-resolved pattern. */
    enum class Style(internal val create: (ULocale) -> DateFormat) {
        /** "16.09.2026" / "Sep 16, 2026" */
        DATE({ DateFormat.getDateInstance(DateFormat.MEDIUM, it) }),

        /** "16. Sept. 2026" / "Sep 16, 2026" (the iOS `.abbreviated` date) */
        ABBREVIATED_DATE({ DateFormat.getInstanceForSkeleton("yMMMd", it) }),

        /** "16. September 2026" / "September 16, 2026" (the iOS `.date` text style) */
        LONG_DATE({ DateFormat.getDateInstance(DateFormat.LONG, it) }),

        /** "08:15" / "8:15 AM" */
        TIME({ DateFormat.getInstanceForSkeleton("jmm", it) }),

        /** "Mittwoch, 16. September" / "Wednesday, September 16" */
        WEEKDAY_DAY_MONTH({ DateFormat.getInstanceForSkeleton("EEEEdMMMM", it) }),

        /** "Mi., 16. Sept." / "Wed, Sep 16" */
        SHORT_WEEKDAY_DAY_MONTH({ DateFormat.getInstanceForSkeleton("EEEdMMM", it) }),

        /** "Mi., 16.9." / "Wed, 9/16" */
        SHORT_WEEKDAY_NUMERIC_DATE({ DateFormat.getInstanceForSkeleton("EEEdM", it) }),

        /**
         * "Mittwoch, 16. September 2026 um 08:15" / "Wednesday, September 16, 2026 at 8:15 AM"
         * (the iOS full date with a short time)
         */
        FULL_DATE_TIME({ DateFormat.getDateTimeInstance(DateFormat.FULL, DateFormat.SHORT, it) }),

        /** "16.09.26, 08:15" / "9/16/26, 8:15 AM" */
        SHORT_DATE_TIME({ DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, it) }),
    }

    companion object {
        private const val MILLIS_PER_SECOND = 1_000L

        /** Creates a formatter for [style] in [locale]; [is24Hour] is the clock of the device. */
        fun of(style: Style, locale: Locale, is24Hour: Boolean): LocalizedDateFormat =
            LocalizedDateFormat(style.create(locale.withHourCycle(is24Hour)))

        private fun Locale.withHourCycle(is24Hour: Boolean): ULocale =
            ULocale.forLocale(this).setKeywordValue("hours", if (is24Hour) "h23" else "h12")
    }
}

/** A [LocalizedDateFormat] for the composition's locale and the device's clock, rebuilt when either changes. */
@Composable
fun rememberDateFormat(style: LocalizedDateFormat.Style): LocalizedDateFormat {
    val locale = LocalConfiguration.current.locales[0]
    val is24Hour = is24HourFormat(LocalContext.current)
    return remember(style, locale, is24Hour) { LocalizedDateFormat.of(style, locale, is24Hour) }
}
