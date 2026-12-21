// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

/**
 * Property tests for the untrusted-HTML renderer: whatever a server or another
 * user puts into a link, only http(s) targets become clickable – never
 * `javascript:`, `intent:`, `file:` or any other scheme, however it is cased,
 * padded, entity-encoded or split by control characters. Fixed seed; the real
 * framework HTML parser runs under Robolectric.
 */
@RunWith(RobolectricTestRunner::class)
class SafeRichTextPropertyTest {

    @Test
    fun onlyHttpTargetsEverBecomeClickable() {
        val random = Random(SEED)
        repeat(ROUNDS) {
            val html = randomBody(random)
            val text = safeAnnotatedString(html, Color.Blue)

            links(text).forEach { target ->
                val scheme = Uri.parse(target).scheme?.lowercase()
                assertTrue("clickable $target from $html", scheme == "http" || scheme == "https")
            }
        }
    }

    @Test
    fun dangerousSchemesAreNeverClickable() {
        DANGEROUS.forEach { href ->
            val text = safeAnnotatedString("""<p>Hi <a href="$href">klick</a></p>""", Color.Blue)
            assertEquals("href=$href", emptyList<String>(), links(text))
            // The link text itself stays readable.
            assertTrue(text.text.contains("klick"))
        }
    }

    @Test
    fun httpLinksStayClickable() {
        val text = safeAnnotatedString("""<a href="https://studip.example.org/x?a=1&amp;b=2">Kurs</a>""", Color.Blue)

        assertEquals(listOf("https://studip.example.org/x?a=1&b=2"), links(text))
    }

    @Test
    fun imagesLeaveNoObjectBoxAndLinksKeepTheirPosition() {
        val text = safeAnnotatedString(
            """<p><img src="https://x.example/smile.gif"> Siehe <a href="https://studip.example.org">Kurs</a></p>""",
            Color.Blue,
        )

        assertFalse(text.text.contains('\uFFFC'))
        val link = text.getLinkAnnotations(0, text.length).single()
        assertEquals("Kurs", text.text.substring(link.start, link.end))
    }

    @Test
    fun plainTextOfABodyWithImagesHasNoObjectBox() {
        val text = htmlToPlainText("""<p><img src="https://x.example/smile.gif"> Bis <b>morgen</b></p>""")

        assertEquals("Bis morgen", text)
    }

    @Test
    fun linksAreAccessibleLinkAnnotations() {
        // A plain string annotation is invisible to TalkBack; a LinkAnnotation
        // is announced and activatable as a link.
        val text = safeAnnotatedString("""<a href="https://studip.example.org">Kurs</a>""", Color.Blue)

        assertTrue(text.getLinkAnnotations(0, text.length).single().item is LinkAnnotation.Url)
    }

    private fun links(text: AnnotatedString): List<String> =
        text.getLinkAnnotations(0, text.length).mapNotNull { (it.item as? LinkAnnotation.Url)?.url }

    private fun randomBody(random: Random): String = buildString {
        repeat(random.nextInt(1, 6)) {
            when (random.nextInt(4)) {
                0 -> append("Text ${random.nextInt()} ")
                1 -> append("<b>fett</b> <i>kursiv</i> ")
                else -> append("""<a href="${randomHref(random)}">link</a> """)
            }
        }
    }

    private fun randomHref(random: Random): String {
        val scheme = SCHEMES.random(random)
        val cased = scheme.map { if (random.nextBoolean()) it.uppercaseChar() else it }.joinToString("")
        val padded = PADDING.random(random) + cased
        // Split the scheme with an entity or a control character now and then.
        val split = if (random.nextInt(4) == 0 && padded.length > 2) {
            val at = random.nextInt(1, padded.length - 1)
            padded.substring(0, at) + SPLITTERS.random(random) + padded.substring(at)
        } else {
            padded
        }
        return split + ":" + TAILS.random(random)
    }

    private companion object {
        const val SEED = 20_260_926L
        const val ROUNDS = 1_500

        val SCHEMES = listOf("javascript", "intent", "file", "content", "data", "vbscript", "http", "https", "market")
        val PADDING = listOf("", " ", "\t", "&#32;", "&#x0A;")
        val SPLITTERS = listOf("&#x09;", "&#10;", "&#0;", "\u0000", "&Tab;", "&#x200B;")
        val TAILS = listOf(
            "alert(1)",
            "//evil.example/x",
            "///etc/passwd",
            "//x#Intent;scheme=http;package=evil;end",
            "text/html;base64,PHNjcmlwdD4=",
        )

        val DANGEROUS = listOf(
            "javascript:alert(1)",
            "JaVaScRiPt:alert(1)",
            " javascript:alert(1)",
            "java&#x09;script:alert(1)",
            "&#106;avascript:alert(1)",
            "javascript&#58;alert(1)",
            "intent://scan/#Intent;scheme=zxing;package=evil;end",
            "file:///data/data/de.studapp2.open/databases/app.db",
            "content://evil.provider/x",
            "data:text/html,<script>alert(1)</script>",
            "vbscript:msgbox",
            "//evil.example/relative",
        )
    }
}
