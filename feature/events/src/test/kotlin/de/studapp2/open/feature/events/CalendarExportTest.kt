// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import de.studapp2.open.core.domain.Event
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CalendarExportTest {

    private fun event(id: String, title: String?, cancelled: Boolean = false) = Event(
        id = id, title = title, description = null, start = 1_700_000_000L,
        end = 1_700_003_600L, location = "Room A; B", courseId = null,
        eventType = null, orgId = "org", isCancelled = cancelled,
    )

    private fun courseNumber(code: String) = "Course number: $code"

    @Test
    fun `ics wraps events in a valid calendar envelope`() {
        val ics = buildIcs(listOf(event("e1", "Lecture")), ::courseNumber, "Termin")
        assertTrue(ics.startsWith("BEGIN:VCALENDAR"))
        assertTrue(ics.trimEnd().endsWith("END:VCALENDAR"))
        assertTrue(ics.contains("BEGIN:VEVENT"))
        assertTrue(ics.contains("UID:e1@studapp2"))
        assertTrue(ics.contains("SUMMARY:Lecture"))
        // UTC stamp form yyyyMMddTHHmmssZ
        assertTrue(Regex("DTSTART:\\d{8}T\\d{6}Z").containsMatchIn(ics))
    }

    @Test
    fun `ics escapes special characters and marks cancellations`() {
        val ics = buildIcs(listOf(event("e2", "A, B; C", cancelled = true)), ::courseNumber, "Termin")
        assertTrue(ics.contains("SUMMARY:A\\, B\\; C"))
        assertTrue(ics.contains("LOCATION:Room A\\; B"))
        assertTrue(ics.contains("STATUS:CANCELLED"))
    }

    @Test
    fun `every event carries a utc dtstamp`() {
        val ics = buildIcs(listOf(event("e1", "Lecture")), ::courseNumber, "Termin", nowMillis = 1_700_000_000_000L)
        assertTrue(ics.contains("DTSTAMP:20231114T221320Z\r\n"), ics)
    }

    @Test
    fun `long lines are folded at 75 octets without splitting umlauts`() {
        val title = "Übung zur Einführung in die Theoretische Informatik – Gruppe Ä, Raum Öffentlichkeit"
        val ics = buildIcs(listOf(event("e4", title)), ::courseNumber, "Termin")

        val physical = ics.split("\r\n")
        physical.forEach { assertTrue(it.toByteArray(Charsets.UTF_8).size <= 75, it) }
        // Unfolding (RFC 5545 §3.1) restores the logical line byte for byte.
        val unfolded = ics.replace("\r\n ", "")
        assertTrue(unfolded.contains("SUMMARY:" + title.replace(",", "\\,")), unfolded)
    }

    @Test
    fun `an event without a title is named as on screen`() {
        val ics = buildIcs(listOf(event("e5", null)), ::courseNumber, "Termin")
        assertTrue(ics.contains("SUMMARY:Termin\r\n"), ics)
    }

    @Test
    fun `line breaks and control characters cannot start a new property`() {
        val escaped = icsEscape("a\r\nEND:VEVENT\rb\u0007c")
        assertEquals("a\\nEND:VEVENT\\nbc", escaped)
    }

    @Test
    fun `ics cleans the title and puts the course number in its own field`() {
        val ics = buildIcs(listOf(event("e3", "Vorlesung: TISS26.413 Logik")), ::courseNumber, "Termin")
        // SUMMARY carries the cleaned title (no embedded course code)…
        assertTrue(ics.contains("SUMMARY:Vorlesung: Logik"), ics)
        assertFalse(ics.contains("SUMMARY:Vorlesung: TISS26.413 Logik"))
        // …and the course number lives in its own DESCRIPTION field.
        assertTrue(ics.contains("DESCRIPTION:Course number: TISS26.413"), ics)
    }
}
