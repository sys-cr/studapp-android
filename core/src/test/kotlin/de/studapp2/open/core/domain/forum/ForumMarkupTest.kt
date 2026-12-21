// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.forum

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration

class ForumMarkupTest {

    @Test
    fun `the server's container is dropped`() {
        val html = """<div class="formatted-content ck-content">Hat jemand Aufgabe 2b verstanden?</div>"""

        assertEquals("Hat jemand Aufgabe 2b verstanden?", ForumMarkup.body(html))
        assertEquals("", ForumMarkup.body(null))
    }

    @Test
    fun `plain text decodes every entity once`() {
        assertEquals("a < b & c", ForumMarkup.plainText("<p>a&nbsp;&lt;&#160;b &#38; c</p>"))
        assertEquals("<b>", ForumMarkup.plainText("&#60;b&#x3E;"))
        assertEquals("&#33;", ForumMarkup.plainText("&amp;#33;"))
        assertEquals("x &#0; y", ForumMarkup.plainText("x &#0; y"))
    }

    @Test
    fun `typed text becomes paragraphs and line breaks and never markup`() {
        assertEquals(
            "<p>Hallo<br>du</p><p>&lt;b&gt; &amp; &quot;x&quot; &#39;y&#39;</p>",
            ForumMarkup.reply("  Hallo\r\ndu\n \n<b> & \"x\" 'y'\n", quote = null),
        )
    }

    @Test
    fun `a quotation comes first with its author and is escaped as well`() {
        val quote = ForumQuote("p1", author = "<Kim>", plainText = "a <script>\nb")

        assertEquals(
            "<blockquote><p><strong>&lt;Kim&gt;:</strong></p><p>a &lt;script&gt;<br>b</p></blockquote><p>Ja</p>",
            ForumMarkup.reply("Ja", quote),
        )
    }

    @Test
    fun `a quotation alone is no reply`() {
        assertEquals("", ForumMarkup.reply("  \n ", ForumQuote("p1", "Kim", "Text")))
    }

    @Test
    fun `quotations are told apart from the text around them`() {
        val parts = ForumMarkup.parts(
            "<p>Davor</p><blockquote class=\"x\"><p>Außen</p><BLOCKQUOTE>Innen</BLOCKQUOTE></blockquote><p>Danach</p>",
        )

        assertEquals(listOf(false, true, false), parts.map { it.isQuote })
        assertEquals("Außen Innen", ForumMarkup.plainText(parts[1].html))
        assertEquals("<p>Danach</p>", parts[2].html)
    }

    @Test
    fun `an unclosed quotation runs to the end and a stray end tag is ignored`() {
        assertEquals(
            listOf(ForumBodyPart("a</blockquote>b", false), ForumBodyPart("c", true)),
            ForumMarkup.parts("a</blockquote>b<blockquote>c"),
        )
    }

    @Test
    fun `the own text leaves quotations out, unless there is nothing else`() {
        assertEquals("Ja Nein", ForumMarkup.ownText("<p>Ja</p><blockquote>Frage</blockquote><p>Nein</p>"))
        assertEquals("Frage", ForumMarkup.ownText("<blockquote>Frage</blockquote>"))
    }

    @Test
    fun `bodies are compared by letters and digits`() {
        assertTrue(ForumMarkup.saysTheSame("<p>Schau: a.de (2)</p>", "Schau <a href=\"x\">a.de</a>  &#40;2)"))
        assertFalse(ForumMarkup.saysTheSame("<p>Ja 1</p>", "<p>Ja 2</p>"))
        assertTrue(ForumMarkup.saysTheSame("<p>!?</p>", "!?"))
        assertFalse(ForumMarkup.saysTheSame("<p>!?</p>", "?"))
    }

    @Test
    fun `a body without text has no parts`() {
        assertEquals(emptyList<ForumBodyPart>(), ForumMarkup.parts("<p><img src=\"x\"></p><blockquote> </blockquote>"))
    }

    @Test
    fun `hostile bodies do not stall`() {
        assertTimeoutPreemptively(Duration.ofSeconds(BUDGET_SECONDS)) {
            listOf("<blockquote", "<blockquote>", "</blockquote>", "&#", "&#x").forEach {
                ForumMarkup.parts(it.repeat(REPEATS))
                ForumMarkup.plainText(it.repeat(REPEATS))
            }
        }
        assertFalse(ForumMarkup.reply("<".repeat(REPEATS), null).contains("<<"))
    }

    private companion object {
        const val REPEATS = 20_000
        const val BUDGET_SECONDS = 5L
    }
}
