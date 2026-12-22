// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.compose.ui.graphics.Color
import de.studapp2.open.core.domain.courseware.CoursewareFileKind
import de.studapp2.open.core.domain.courseware.CoursewareText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoursewareFileLinkTest {
    private val hosts = setOf("studip.example.org")
    private val id = "a605e05fe4ad18233b5dff033dd1128e"
    private val opened = mutableListOf<Pair<String, CoursewareFileKind?>>()
    private val openFile: (String, CoursewareFileKind?) -> Unit = { fileId, kind -> opened += fileId to kind }

    @Test
    fun `a file link opens the file in the app with its kind`() {
        openFileLink("studapp-file-open:$id?type=application/pdf", openFile)
        openFileLink("studapp-file-open:$id?type=video/mp4", openFile)
        openFileLink("studapp-file-open:$id", openFile)

        assertEquals(
            listOf(CoursewareFileKind.Download, CoursewareFileKind.Video, CoursewareFileKind.Download).map { id to it },
            opened,
        )
    }

    @Test
    fun `other addresses open nothing`() {
        openFileLink("studapp-file-open:../users/me", openFile)
        openFileLink("https://studip.example.org/sendfile.php?file_id=$id", openFile)

        assertTrue(opened.isEmpty())
    }

    @Test
    fun `the icon placeholders become data addresses`() {
        val rich = CoursewareText.parse(
            """<p><a href="sendfile.php?type=0&amp;file_id=$id&amp;file_name=Folien.pptx">Folien</a></p>""",
            hosts,
        )
        val html = CoursewareImageData.withFileIcons(rich, Color.White, Color.Black).html

        assertFalse("studapp-file-icon:" in html.substringAfter("class=\"studapp-file-icon\""))
        assertTrue("src=\"data:image/svg+xml;base64," in html)
        assertTrue("href=\"studapp-file-open:$id?type=application/vnd." in html)
    }

    @Test
    fun `text without file links stays the same object`() {
        val rich = CoursewareText.parse("<p>Text</p>", hosts)
        assertSame(rich, CoursewareImageData.withFileIcons(rich, Color.White, Color.Black))
    }
}
