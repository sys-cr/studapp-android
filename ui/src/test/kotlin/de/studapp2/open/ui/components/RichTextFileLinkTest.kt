// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Links to files of the instance: icon in front, opened by the app, everything else unchanged. */
@RunWith(RobolectricTestRunner::class)
class RichTextFileLinkTest {
    private val opened = mutableListOf<String>()
    private val fileLink: (String) -> RichTextFileLink? = { href ->
        if (href.startsWith("sendfile.php")) RichTextFileLink("application/pdf") { opened += href } else null
    }

    @Test
    fun aFileLinkGetsItsIconAndOpensInTheApp() {
        val html = """<p>Siehe <a href="sendfile.php?file_id=x">Skript</a> """ +
            """und <a href="https://x.example">Web</a>.</p>"""
        val text = safeAnnotatedString(html, Color.Blue, fileLink)

        // One placeholder character for the icon, in front of the link text.
        assertEquals("Siehe  Skript und Web.", text.text)
        val links = text.getLinkAnnotations(0, text.length).sortedBy { it.start }
        assertEquals(2, links.size)
        val file = links[0]
        assertEquals("Siehe ".length, file.start)
        assertEquals(" Skript", text.text.substring(file.start, file.end))
        val clickable = file.item as LinkAnnotation.Clickable
        assertEquals(FILE_LINK_TAG, clickable.tag)
        clickable.linkInteractionListener?.onClick(clickable)
        assertEquals(listOf("sendfile.php?file_id=x"), opened)
        assertEquals("Web", text.text.substring(links[1].start, links[1].end))
        assertTrue(links[1].item is LinkAnnotation.Url)

        val icons = text.getStringAnnotations(0, text.length).filter { it.item.startsWith("studapp-file-icon:") }
        assertEquals(listOf("studapp-file-icon:PDF"), icons.map { it.item })
        assertEquals(file.start, icons.single().start)
    }

    @Test
    fun stylesAfterAnIconStayOnTheirText() {
        val html = """<p><a href="sendfile.php?file_id=x">A</a> <b>fett</b></p>"""
        val text = safeAnnotatedString(html, Color.Blue, fileLink)

        val bold = text.spanStyles.single { it.item.fontWeight == FontWeight.Bold }
        assertEquals("fett", text.text.substring(bold.start, bold.end))
    }

    @Test
    fun withoutAResolverRelativeLinksStayPlainText() {
        val text = safeAnnotatedString("""<p><a href="sendfile.php?file_id=x">Skript</a></p>""", Color.Blue)

        assertEquals("Skript", text.text)
        assertTrue(text.getLinkAnnotations(0, text.length).isEmpty())
    }
}
