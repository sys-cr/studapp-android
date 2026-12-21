// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Lists, tables and the length limit of the rich-text renderer, with the real framework parser. */
@RunWith(RobolectricTestRunner::class)
class RichTextStructureTest {

    @Test
    fun bulletListsKeepTheirBullets() {
        val text = htmlToPlainText("<p>Kapitel</p><ul><li>Eins</li><li>Zwei</li></ul>")

        assertEquals("Kapitel\n• Eins\n• Zwei", text)
    }

    @Test
    fun orderedListsAreNumberedAndNestedListsIndented() {
        val text = htmlToPlainText("<OL><li>A<ul><li>a</li></ul></li><li>B</li></OL>")

        assertEquals("1. A\n • a\n2. B", text)
    }

    @Test
    fun tablesBecomeOneLinePerRowWithBoldHeaders() {
        val html = """<table class="content"><tr><th>Begriff</th><th>Bedeutung</th></tr>""" +
            "<tr><td>Eingabe</td><td>Daten am Anfang</td></tr></table>"
        val text = safeAnnotatedString(html, Color.Blue)

        assertEquals("Begriff · Bedeutung\nEingabe · Daten am Anfang", text.text)
        val bold = text.spanStyles.filter { it.item.fontWeight == FontWeight.Bold }
            .map { text.text.substring(it.start, it.end) }
        assertEquals(listOf("Begriff", "Bedeutung"), bold)
    }

    @Test
    fun unwrappedLayoutCellsReadAsBlocksWithoutCellSeparators() {
        // What a Courseware layout table leaves after its picture: the rest of the picture's cell, then the text cell.
        val text = htmlToPlainText("</div><div><p>Der Dokument-Block zeigt eine Datei.</p></div><p>Nachher</p>")

        assertEquals("Der Dokument-Block zeigt eine Datei.\nNachher", text)
    }

    @Test
    fun linksInsideListsStayLinks() {
        val text = safeAnnotatedString("""<ul><li><a href="https://x.example">x</a></li></ul>""", Color.Blue)
        assertEquals(1, text.getLinkAnnotations(0, text.length).size)
    }

    @Test
    fun theLimitAppliesBeforeParsing() {
        val html = "<p>" + "a".repeat(RICH_TEXT_MAX_INPUT_LENGTH) + "</p><p>tail</p>"
        val text = htmlToPlainText(html)

        assertTrue(text.length <= RICH_TEXT_MAX_INPUT_LENGTH)
        assertTrue(!text.contains("tail"))
    }

    @Test
    fun lookalikeTagsAreNotRenamed() {
        assertEquals("x", htmlToPlainText("<lix>x</lix>"))
        assertEquals("• y", htmlToPlainText("<li>y</li>"))
    }
}
