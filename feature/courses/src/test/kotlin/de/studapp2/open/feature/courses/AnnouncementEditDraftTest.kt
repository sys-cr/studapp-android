// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import de.studapp2.open.core.domain.Announcement
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.time.Instant
import java.util.concurrent.TimeUnit

/** The composer's starting point when an existing announcement is edited. */
class AnnouncementEditDraftTest {

    @Test
    fun `a plain text body comes back exactly as stored`() {
        val stored = "Zeile 1\n\nZeile 2 & <b>kein HTML</b> a < b"

        val body = editableAnnouncementBody(stored)

        assertEquals(stored, body.text)
        assertFalse(body.losesFormatting)
    }

    @Test
    fun `a web editor body becomes text with its paragraphs and line breaks`() {
        val stored = "<!--HTML--><p>Liebe Studierende,</p>\n<p>die Klausur ist am<br />14.&nbsp;Februar.</p>"

        val body = editableAnnouncementBody(stored)

        assertEquals("Liebe Studierende,\n\ndie Klausur ist am\n14. Februar.", body.text)
        assertFalse(body.losesFormatting)
    }

    @Test
    fun `lists, links and entities survive as text and flag lost formatting`() {
        val stored = "<!-- HTML --><p>Bitte <strong>mitbringen</strong>:</p><ul><li>Ausweis</li>" +
            "<li>Stift &amp; Papier</li></ul>" +
            "<p><a href=\"https://x.test\">Raumplan</a> &#8211; &quot;A&quot; &#x2192; B</p>"

        val body = editableAnnouncementBody(stored)

        assertEquals("Bitte mitbringen:\n\n- Ausweis\n- Stift & Papier\n\nRaumplan – \"A\" → B", body.text)
        assertTrue(body.losesFormatting)
    }

    @Test
    fun `scripts, styles and comments never reach the text`() {
        val body = editableAnnouncementBody(
            "<!--HTML--><style>p{}</style><p>Text<!-- intern --></p><script>x()</script>",
        )

        assertEquals("Text", body.text)
    }

    @Test
    fun `the date shown is the last visible day stud ip stored`() {
        // Sent as 5 Nov, stored as the midnight after it (UTC as sent by the app).
        assertEquals(day("2026-11-05"), lastVisibleDayMillis(Instant.parse("2026-11-06T00:00:00Z").epochSecond))
        // Chosen in the web interface: midnight after 5 Nov in Berlin.
        assertEquals(day("2026-11-05"), lastVisibleDayMillis(Instant.parse("2026-11-05T23:00:00Z").epochSecond))
    }

    @Test
    fun `the draft takes title, text and end of the announcement`() {
        val draft = announcementEditDraft(
            announcement(content = "Text", expire = Instant.parse("2026-11-06T00:00:00Z").epochSecond),
        )

        assertEquals("Titel", draft.title)
        assertEquals("Text", draft.body)
        assertTrue(draft.hasExpiry)
        assertEquals(day("2026-11-05"), draft.expiresAtMillis)
    }

    @Test
    fun `an announcement without an end starts without one`() {
        val draft = announcementEditDraft(announcement(content = "Text", expire = null))

        assertFalse(draft.hasExpiry)
        assertNull(draft.expiresAtMillis)
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    fun `a web editor body of never-closed tags is converted in linear time`() {
        listOf("<", "<a", "<li", "<hr", "<script", "<script>", "<!--").forEach { unit ->
            val stored = "<!--HTML-->" + unit.repeat(HOSTILE_SIZE / unit.length)
            val started = System.nanoTime()
            editableAnnouncementBody(stored)
            val millis = (System.nanoTime() - started) / 1_000_000
            assertTrue(millis < 1_000, "'$unit' took $millis ms")
        }
    }

    @Test
    fun `a never-closed comment or script hides the rest of a web editor body`() {
        assertEquals("Sichtbar", editableAnnouncementBody("<!--HTML--><p>Sichtbar</p><!-- offen <p>weg</p>").text)
        assertEquals("Sichtbar", editableAnnouncementBody("<!--HTML--><p>Sichtbar</p><script>weg()").text)
    }

    private fun day(date: String) = Instant.parse("${date}T00:00:00Z").toEpochMilli()

    private fun announcement(content: String, expire: Long?) = Announcement(
        id = "n1",
        title = "Titel",
        content = content,
        mkdate = 0,
        expire = expire,
        authorId = null,
        courseId = "c1",
        orgId = "org",
    )

    private companion object {
        const val HOSTILE_SIZE = 64 * 1_024
    }
}
