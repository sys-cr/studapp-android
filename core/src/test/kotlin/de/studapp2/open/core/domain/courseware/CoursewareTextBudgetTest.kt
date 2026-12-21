// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import de.studapp2.open.core.domain.courseware.CoursewareText.Segment
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.util.concurrent.TimeUnit

/**
 * Time budget for splitting a text block. The HTML comes from the course's
 * authors and is split while the page composes; a pattern that rescans the
 * rest of the input from every never-closed tag (`<a<a<a…`) is quadratic in
 * its length. Every input below is [SIZE] characters; linear parsing takes
 * milliseconds.
 */
class CoursewareTextBudgetTest {
    private val hosts = setOf("studip.example.org")

    @Test
    @Timeout(value = BUDGET_SECONDS, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    fun `splitting hostile markup stays within the budget`() {
        HOSTILE.forEach { (name, html) ->
            val started = System.nanoTime()
            CoursewareText.split(html, hosts)
            val millis = (System.nanoTime() - started) / 1_000_000
            assertTrue(millis < PER_INPUT_MILLIS, "$name took $millis ms")
        }
    }

    @Test
    fun `an image after a never-closed tag still splits the text`() {
        val split = CoursewareText.split("""<p>a <b</p><img src="https://cdn.example.com/x.png"><p>b</p>""", hosts)

        assertEquals(3, split.segments.size)
        assertEquals("https://cdn.example.com/x.png", (split.segments[1] as Segment.ExternalImage).url)
    }

    @Test
    fun `an image inside a never-closed script is skipped`() {
        val html = """<p>a</p><script>var x = 1;<img src="https://cdn.example.com/x.png">"""
        val split = CoursewareText.split(html, hosts)

        assertTrue(split.segments.none { it is Segment.ExternalImage })
    }

    private companion object {
        const val SIZE = 64 * 1_024
        const val BUDGET_SECONDS = 20L
        const val PER_INPUT_MILLIS = 1_000L

        fun repeatTo(unit: String) = unit.repeat(SIZE / unit.length)

        val HOSTILE: List<Pair<String, String>> = listOf(
            "open angles" to repeatTo("<"),
            "unclosed tags" to repeatTo("<a"),
            "unclosed images" to repeatTo("<img "),
            "unclosed scripts" to repeatTo("<script"),
            "unclosed script blocks" to repeatTo("<script>"),
            "unclosed comments" to repeatTo("<!--"),
            "unclosed tags between images" to repeatTo("<a<img src=\"/x\">"),
        )
    }
}
