// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.util.concurrent.TimeUnit

/** The same cases as the iOS `HtmlBodySanitizerTests`, plus the bypasses its fuzzer found. */
class HtmlBodySanitizerTest {
    private fun sanitize(html: String) = HtmlBodySanitizer.sanitize(html)

    @Test
    fun `script blocks go with their content, in any case and with attributes`() {
        assertEquals("<p>Hallo</p>", sanitize("<p>Hallo</p><script>alert('xss')</script>"))
        assertEquals("<p>x</p>", sanitize("<script src='evil.js' type='text/javascript'></script><p>x</p>"))
        assertEquals("ok", sanitize("<SCRIPT>alert(1)</SCRIPT>ok"))
    }

    @Test
    fun `event attributes go, quoted or not, and the rest of the tag stays`() {
        assertEquals("<p>x</p>", sanitize("<p onclick=\"steal()\">x</p>"))
        assertEquals("<img src=\"x\">", sanitize("<img src=\"x\" onerror=\"alert(1)\">"))
        assertEquals("<a href=\"x\">x</a>", sanitize("<a onclick=alert(1) href=\"x\">x</a>"))
        assertEquals("<img src=\"x\">", sanitize("<img src=\"x\" onload=\"a()\" onerror='b()' onclick=c()>"))
        assertFalse("onerror" in sanitize("<img/onerror=alert(1) src=x>").lowercase())
        assertFalse("onerror" in sanitize("<img alt=\"a>b\" onerror=\"x()\">").lowercase())
    }

    @Test
    fun `script urls are blocked`() {
        assertEquals("<a href=\"blocked:\">link</a>", sanitize("<a href=\"javascript:alert(1)\">link</a>"))
        val data = sanitize("<a href=\"data:text/html,<script>alert(1)</script>\">x</a>")
        assertFalse("data:text/html" in data.lowercase())
    }

    @Test
    fun `frames, styles, objects and embeds are dropped`() {
        assertEquals("after", sanitize("<iframe src=\"https://evil.example/\"></iframe>after"))
        assertEquals("<p>x</p>", sanitize("<style>body{display:none}</style><p>x</p>"))
        assertEquals("good", sanitize("<object data=\"x.swf\"></object><embed src=\"y.swf\">good"))
    }

    @Test
    fun `ordinary markup and inline styles stay as written`() {
        val input = "<p>Wichtig: <strong>Fristen</strong> beachten.</p>" +
            "<figure class=\"image image_resized\" style=\"width:87.13%;\"><img src=\"a.png\" alt=\"\"></figure>" +
            "<p>Siehe <a href=\"https://www.studip.de/\">Stud.IP</a>.</p><p>Termine: online=ja</p>"
        assertEquals(input, sanitize(input))
    }

    @Test
    fun `nested tags do not reassemble`() {
        val meta = sanitize("<me<meta>ta http-equiv=\"refresh\" content=\"0;url=https://evil.example/\">hi")
        assertFalse("<meta" in meta.lowercase(), meta)
        assertFalse("<script" in sanitize("<scr<script></script>ipt>alert(1)</script>").lowercase())
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "<script src=//evil.example/x.js <p>",
            "<iframe src=https://evil.example",
            "<img src=\"x\"onerror=\"alert(1)\">",
            "<a href=\"java&#115;cript:alert(1)\">x</a>",
            "<a href=\"&#x6A;avascript:alert(1)\">x</a>",
            "<a href=\"java\tscript:alert(1)\">x</a>",
            "<a href=\"java&#10;script:alert(1)\">x</a>",
            "<a href=\"javascript&colon;alert(1)\">x</a>",
            "<a href=\"data&colon;text/html,x\">x</a>",
            "<meta http-equiv=refresh content=0>",
            "<a href=\"x\" onmouseover=\"y()\">",
        ],
    )
    fun `the bypasses the fuzzer found are neutralised`(input: String) {
        val output = sanitize(input).lowercase()
        listOf("<script", "<iframe", "onerror", "onmouseover", "javascript", "data:text/html", "<meta").forEach {
            assertFalse(it in output, "$it in $output")
        }
        assertEquals(sanitize(input), sanitize(sanitize(input)), "fixpoint")
    }

    @Test
    fun `stray angles become text`() {
        assertEquals("a &lt; b", sanitize("a < b"))
        assertEquals("", sanitize("<p class=\"open"))
    }

    @Test
    fun `input at the cap passes whole, one character more is cut`() {
        val limit = HtmlBodySanitizer.MAX_INPUT_LENGTH
        val exact = "a".repeat(limit)
        assertEquals(limit, sanitize(exact).length)
        assertEquals(limit, sanitize(exact + "b").length)
    }

    @Test
    fun `output grown past the cap is cut before a tag and stays a fixpoint`() {
        val output = sanitize("a".repeat(HtmlBodySanitizer.MAX_INPUT_LENGTH - 10) + "<b>bold</b>")
        assertTrue(output.length <= HtmlBodySanitizer.MAX_INPUT_LENGTH)
        assertFalse(output.endsWith("<b"))
        assertEquals(output, sanitize(output))
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    fun `pathological input stays linear`() {
        listOf("<", "<a title=\"", "<script", "<style>", "<img src=x onerror", "</script>").forEach { unit ->
            val output = sanitize(unit.repeat(HtmlBodySanitizer.MAX_INPUT_LENGTH / unit.length))
            assertTrue(output.length <= HtmlBodySanitizer.MAX_INPUT_LENGTH)
        }
    }
}
