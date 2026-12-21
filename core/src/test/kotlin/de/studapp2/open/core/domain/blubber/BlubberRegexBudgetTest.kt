// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Time budget for the regular expressions that parse chat HTML. Message bodies
 * come from other users; a pattern that backtracks quadratically over a long,
 * never-closed tag (`<<<<…`, `<img <img …`) froze the list while it parsed.
 * Every input below is [SIZE] characters; linear parsing takes milliseconds.
 */
class BlubberRegexBudgetTest {

    @Test
    @Timeout(value = BUDGET_SECONDS, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    fun `plain text of hostile markup stays within the budget`() {
        HOSTILE.forEach { (name, body) ->
            val started = System.nanoTime()
            BlubberMarkup.plainText(body)
            BlubberMarkup.body(body)
            assertWithinBudget(name, started)
        }
    }

    @Test
    @Timeout(value = BUDGET_SECONDS, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    fun `image extraction from hostile markup stays within the budget`() {
        HOSTILE.forEach { (name, body) ->
            val started = System.nanoTime()
            BlubberMediaPolicy.imageSources(body)
            assertWithinBudget(name, started)
        }
    }

    /**
     * Property: on random tag soup (fixed seed) the bounded patterns still find
     * exactly what well-formed markup contains – the bounds must not change results.
     */
    @Test
    fun `bounded patterns keep their results on random markup`() {
        val random = Random(SEED)
        repeat(ROUNDS) {
            val parts = List(random.nextInt(0, 12)) { PIECES.random(random) }
            val html = parts.joinToString("")
            val expectedImages = parts.filter { it.startsWith("<img") }
                .map { it.substringAfter("src=\"").substringBefore('"').replace("&amp;", "&") }
                .distinct()
                .take(BlubberMediaPolicy.MAX_IMAGES_PER_MESSAGE)
            assertEquals(expectedImages, BlubberMediaPolicy.imageSources(html), html)
            val plain = BlubberMarkup.plainText(html)
            assertTrue('<' !in plain && '>' !in plain, "tag left in '$plain' from $html")
        }
    }

    private fun assertWithinBudget(name: String, startedNanos: Long) {
        val millis = (System.nanoTime() - startedNanos) / 1_000_000
        assertTrue(millis < PER_INPUT_MILLIS, "$name took $millis ms")
    }

    private companion object {
        const val SIZE = 200_000
        const val BUDGET_SECONDS = 20L
        const val PER_INPUT_MILLIS = 1_000L
        const val SEED = 20_260_926L
        const val ROUNDS = 2_000

        fun repeatTo(unit: String) = unit.repeat(SIZE / unit.length)

        val HOSTILE: List<Pair<String, String>> = listOf(
            "open angles" to repeatTo("<"),
            "unclosed tags" to repeatTo("<a"),
            "unclosed breaks" to repeatTo("<br "),
            "unclosed block ends" to repeatTo("</p"),
            "unclosed images" to repeatTo("<img "),
            "image without quote end" to repeatTo("<img src=\"x"),
            "sources without tag end" to "<img " + repeatTo(" src=\"a\""),
            "sources with open quote" to "<img" + repeatTo(" src=\""),
            "container never closed" to "<div class=\"formatted-content\">" + repeatTo("<div>x"),
            "entities" to repeatTo("&amp;lt;"),
        )

        val PIECES = listOf(
            "Hallo ",
            "<p>Absatz</p>",
            "<br/>",
            "<b>fett</b>",
            "&amp; &quot;zitiert&quot;",
            """<img src="https://studip.example.org/a.png">""",
            """<img alt="x" src="https://studip.example.org/b.png?x=1&amp;y=2" />""",
            """<img class="c" src="/sendfile.php?id=3">""",
            """<a href="https://x.example">Link</a>""",
        )
    }
}
