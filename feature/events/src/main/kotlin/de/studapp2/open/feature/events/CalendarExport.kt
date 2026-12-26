// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.EventTitleCleaner
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Builds an iCalendar (.ics) document from the upcoming events and hands it to the
 * system via a share/open chooser – a one-off snapshot export. The live, always-in-sync
 * subscription path lives in [CalendarSubscribeSheet] (webcal feed via the user's iCal
 * key); this static export stays as a convenience for offline / one-time import.
 * [describeCourseNumber] renders the localized course-number line (app locale).
 */
internal fun buildIcs(
    events: List<Event>,
    describeCourseNumber: (String) -> String,
    untitled: String,
    nowMillis: Long = System.currentTimeMillis(),
): String {
    val stamp = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val sb = StringBuilder()
    fun line(content: String) {
        sb.append(foldIcsLine(content)).append("\r\n")
    }
    line("BEGIN:VCALENDAR")
    line("VERSION:2.0")
    line("PRODID:-//de.studapp2.open//Android//EN")
    // RFC 5545 requires DTSTAMP in every VEVENT; calendar apps that follow it
    // strictly reject the whole file without one.
    val created = stamp.format(Date(nowMillis))
    for (e in events) {
        line("BEGIN:VEVENT")
        line("UID:${icsEscape(e.id)}@studapp2")
        line("DTSTAMP:$created")
        line("DTSTART:${stamp.format(Date(e.start * 1000))}")
        line("DTEND:${stamp.format(Date(e.end * 1000))}")
        // SUMMARY carries the cleaned title; the internal course number goes into
        // its own DESCRIPTION field instead of being embedded in the title.
        line("SUMMARY:${icsEscape(e.displayTitle ?: untitled)}")
        e.title?.let { EventTitleCleaner.courseCode(it) }
            ?.let { line("DESCRIPTION:${icsEscape(describeCourseNumber(it))}") }
        e.location?.let { line("LOCATION:${icsEscape(it)}") }
        if (e.isCancelled) line("STATUS:CANCELLED")
        line("END:VEVENT")
    }
    line("END:VCALENDAR")
    return sb.toString()
}

/**
 * Escapes the characters iCalendar text values must not contain literally.
 * Every line break form becomes `\n`; other control characters are not
 * allowed in a TEXT value and are dropped.
 */
internal fun icsEscape(s: String): String = s
    .replace("\\", "\\\\")
    .replace(";", "\\;")
    .replace(",", "\\,")
    .replace("\r\n", "\n").replace("\r", "\n")
    .replace("\n", "\\n")
    .filter { it == '\t' || !it.isISOControl() }

/**
 * Folds a content line into chunks of at most 75 octets (RFC 5545 §3.1), each
 * continuation starting with a space. Splits only between characters, never
 * inside a UTF-8 sequence or a surrogate pair, so umlauts survive the fold.
 */
internal fun foldIcsLine(line: String): String {
    val out = StringBuilder()
    var octets = 0
    var i = 0
    while (i < line.length) {
        val cp = line.codePointAt(i)
        val chars = Character.charCount(cp)
        val size = line.substring(i, i + chars).toByteArray(Charsets.UTF_8).size
        if (octets + size > ICS_LINE_OCTETS) {
            out.append("\r\n ")
            // The leading space counts towards the next line's 75 octets.
            octets = 1
        }
        out.appendCodePoint(cp)
        octets += size
        i += chars
    }
    return out.toString()
}

private const val ICS_LINE_OCTETS = 75

/**
 * Writes the ICS to the app cache and launches a chooser so a calendar app can
 * import it. Returns false if there are no events to export.
 */
internal fun exportEventsToCalendar(context: Context, events: List<Event>): Boolean {
    if (events.isEmpty()) return false
    return runCatching {
        val dir = File(context.cacheDir, "calendar").apply { mkdirs() }
        val file = File(dir, "studapp-events.ics")
        val untitled = context.getString(R.string.events_default_title)
        file.writeText(buildIcs(events, { context.getString(R.string.events_ics_course_number, it) }, untitled))
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "text/calendar")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}
