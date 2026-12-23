// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class CoursewareTextTest {
    private val hosts = setOf("studip.example.org")
    private val fileId = "c86a2f0fcf5e9418296413f3d37aa5e5"
    private val src = "https://studip.example.org/sendfile.php?type=0&amp;file_id=$fileId&amp;file_name=d.png"
    private val placeholder = "studapp-file:$fileId"

    @Test
    fun `the recorded text block keeps its internal image in place`() {
        val text = CoursewareFixtures.page("element-2.json").blocks[1] as CoursewareBlock.Text
        val rich = CoursewareText.parse(text.html, hosts)

        assertFalse(rich.truncated)
        assertEquals(listOf(fileId), rich.images.map { it.fileId })
        assertTrue("src=\"$placeholder\"" in rich.html)
        assertTrue("<table" in rich.html)
        assertFalse("sendfile.php" in rich.html.substringBefore("<table"))
    }

    @Test
    fun `a picture in a layout table stays in its cell with the figure width`() {
        val html = """<figure class="table"><table class="content"><tbody><tr><td>""" +
            """<figure class="image image_resized" style="width:87.13%;"><img src="$src" alt=""></figure>""" +
            """</td><td><h2>Audio</h2></td></tr></tbody></table></figure>"""
        val rich = CoursewareText.parse(html, hosts)

        val cell = rich.html.indexOf("<td><figure")
        val image = rich.html.indexOf(placeholder)
        val heading = rich.html.indexOf("<h2>Audio")
        assertTrue(cell in 0 until image && image < heading)
        assertTrue("style=\"width:87.13%;\"" in rich.html)
    }

    @Test
    fun `the same file is listed once`() {
        val tag = """<img src="$src" alt="x">"""
        val rich = CoursewareText.parse("<p>$tag</p><p>$tag</p>", hosts)

        assertEquals(1, rich.images.size)
        assertEquals(2, rich.html.split(placeholder).size - 1)
    }

    @Test
    fun `an external image becomes a link, an unsafe one only text`() {
        val rich = CoursewareText.parse(
            """<p><img src="https://cdn.example/t.gif" alt="A &amp; B">""" +
                """<img src="http://cdn.example/x.png" alt="C"></p>""",
            hosts,
        )

        assertTrue(rich.images.isEmpty())
        assertFalse("<img" in rich.html)
        assertTrue("""<a class="studapp-external-image" href="https://cdn.example/t.gif">A &amp; B</a>""" in rich.html)
        assertTrue("""<span class="studapp-external-image">C</span>""" in rich.html)
    }

    @Test
    fun `an external image without alt is labelled with its host`() {
        val rich = CoursewareText.parse("""<img src="https://cdn.example/x.png">""", hosts)
        assertTrue(">cdn.example</a>" in rich.html)
    }

    @Test
    fun `scripts and handlers are sanitized before rewriting`() {
        val rich = CoursewareText.parse("""<p onclick="x()">a<script>alert(1)</script></p>""", hosts)
        assertFalse("script" in rich.html)
        assertFalse("onclick" in rich.html)
    }

    @Test
    fun `a picture relative to the instance base is internal and its address is no alt`() {
        // As in Stud.IP's Courseware tutorial: no leading slash, the alt repeats the src.
        val id = "a605e05fe4ad18233b5dff033dd1128e"
        val address = "sendfile.php?type=0&amp;file_id=$id&amp;file_name=Aufbau_Courseware.png"
        val rich = CoursewareText.parse("""<p><img src="$address" alt="$address"></p>""", hosts)

        val image = rich.images.single()
        assertEquals(id, image.fileId)
        assertEquals("Aufbau_Courseware.png", image.fileName)
        assertNull(image.alt)
        assertTrue("src=\"studapp-file:$id\" alt=\"Aufbau_Courseware.png\"" in rich.html)
        assertFalse("sendfile.php" in rich.html)
    }

    @Test
    fun `a decorative empty alt stays empty`() {
        val rich = CoursewareText.parse("""<p><img src="$src" alt=""></p>""", hosts)
        assertTrue("alt=\"\"" in rich.html)
    }

    @Test
    fun `a link to a file of the instance opens in the app behind its icon`() {
        val rich = CoursewareText.parse(
            """<p>Siehe <a href="sendfile.php?force_download=1&amp;type=0&amp;file_id=$fileId""" +
                """&amp;file_name=Skript.pdf" target="_blank">das Skript</a>.</p>""",
            hosts,
        )

        assertEquals(
            """<p>Siehe <a class="studapp-file-link" href="studapp-file-open:$fileId?type=application/pdf">""" +
                """<img class="studapp-file-icon" src="studapp-file-icon:application/pdf" """ +
                """alt="" aria-hidden="true">""" +
                """das Skript</a>.</p>""",
            rich.html,
        )
        assertTrue(rich.images.isEmpty())
        assertEquals(
            CoursewareText.FileLinkTarget(fileId, "application/pdf"),
            CoursewareText.fileLinkTarget("studapp-file-open:$fileId?type=application/pdf"),
        )
    }

    @Test
    fun `a file-refs link has the generic icon and other links stay as they are`() {
        val rich = CoursewareText.parse(
            """<p><a href="https://studip.example.org/jsonapi.php/v1/file-refs/$fileId/content">A</a>""" +
                """<a href="https://evil.example.com/sendfile.php?file_id=$fileId">B</a></p>""",
            hosts,
        )

        val icon = """<img class="studapp-file-icon" src="studapp-file-icon:""""
        assertTrue("""href="studapp-file-open:$fileId">$icon""" in rich.html)
        assertTrue("""<a href="https://evil.example.com/sendfile.php?file_id=$fileId">B</a>""" in rich.html)
        assertNull(CoursewareText.fileLinkTarget("studapp-file-open:../users/me"))
        assertNull(CoursewareText.fileLinkTarget("https://studip.example.org/sendfile.php?file_id=$fileId"))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "https://evil.example.com/sendfile.php?file_id=c86a2f0fcf5e9418296413f3d37aa5e5",
            "https://studip.example.org.evil.com/sendfile.php?file_id=c86a2f0fcf5e9418296413f3d37aa5e5",
            "https://user@studip.example.org/sendfile.php?file_id=c86a2f0fcf5e9418296413f3d37aa5e5",
            "https://studip.example.org/other.php?file_id=c86a2f0fcf5e9418296413f3d37aa5e5",
            "https://studip.example.org/sendfile.php?file_id=../users/me",
            "https://studip.example.org/sendfile.php?file_id=C86A2F0FCF5E9418296413F3D37AA5E5",
            "javascript:alert(1)",
            "//evil.example.com/sendfile.php?file_id=c86a2f0fcf5e9418296413f3d37aa5e5",
        ],
    )
    fun `only the instance's own sendfile with a valid id is internal`(src: String) {
        assertNull(CoursewareText.internalFile(src, hosts))
    }

    @Test
    fun `entities, parameter order and relative paths`() {
        val rich = CoursewareText.parse(
            """<img src="/sendfile.php?type=0&#38;file_name=a%20b.png&amp;file_id=$fileId">""",
            hosts,
        )
        assertEquals(CoursewareText.Image(fileId, null, "a b.png"), rich.images.single())
    }

    @Test
    fun `the length limit applies before parsing`() {
        val html = "<p>" + "x".repeat(CoursewareText.MAX_HTML_LENGTH) + "</p><img src=\"$src\">"
        val rich = CoursewareText.parse(html, hosts)

        assertTrue(rich.truncated)
        assertTrue(rich.images.isEmpty())
        assertTrue(rich.html.length <= CoursewareText.MAX_HTML_LENGTH)
    }

    @Test
    fun `visible content counts pictures but not whitespace`() {
        assertFalse(CoursewareText.parse("<p> </p><p>&nbsp;</p>", hosts).hasVisibleContent)
        assertTrue(CoursewareText.parse("<p><img src=\"$src\"></p>", hosts).hasVisibleContent)
        assertTrue(CoursewareText.parse("<p>a</p>", hosts).hasVisibleContent)
    }

    @Test
    fun `an image without src is dropped`() {
        val rich = CoursewareText.parse("<p>a<img alt=\"x\">b</p>", hosts)
        assertEquals("<p>ab</p>", rich.html)
    }

    private companion object {
        const val FILE_ID = "a605e05fe4ad18233b5dff033dd1128e"
    }
}
