// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import de.studapp2.open.core.domain.courseware.CoursewareText.Segment
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class CoursewareTextTest {
    private val hosts = setOf("studip.example.org")

    @Test
    fun `the recorded text block splits at its internal image`() {
        val text = CoursewareFixtures.page("element-2.json").blocks[1] as CoursewareBlock.Text
        val split = CoursewareText.split(text.html, hosts)

        assertFalse(split.truncated)
        assertEquals(3, split.segments.size)
        assertTrue(split.segments[0] is Segment.Html)
        val image = split.segments[1] as Segment.InternalImage
        assertEquals("c86a2f0fcf5e9418296413f3d37aa5e5", image.fileId)
        assertEquals("Ablaufdiagramm eines Algorithmus", image.alt)
        assertEquals("diagramm.png", image.fileName)
        assertTrue((split.segments[2] as Segment.Html).html.contains("<table"))
    }

    @Test
    fun `external images are never internal`() {
        val split = CoursewareText.split("""<p>a</p><img src="https://cdn.example.com/x.png" alt="X"><p>b</p>""", hosts)
        val image = split.segments[1] as Segment.ExternalImage
        assertEquals("https://cdn.example.com/x.png", image.url)
        assertEquals("X", image.alt)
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
        val image = CoursewareText.image(
            """ src="/sendfile.php?type=0&#38;file_name=a%20b.png&amp;file_id=c86a2f0fcf5e9418296413f3d37aa5e5" """,
            hosts,
        ) as Segment.InternalImage
        assertEquals("c86a2f0fcf5e9418296413f3d37aa5e5", image.fileId)
        assertEquals("a b.png", image.fileName)
    }

    @Test
    fun `a picture relative to the instance base is internal and its address is no caption`() {
        // As in Stud.IP's Courseware tutorial: no leading slash, the alt repeats the src.
        val src = "sendfile.php?type=0&amp;file_id=a605e05fe4ad18233b5dff033dd1128e&amp;file_name=Aufbau_Courseware.png"
        val alt = "sendfile.php?type=0&amp;file_id=a605e05fe4ad18233b5dff033dd1128e&amp;file_name=Aufbau_Courseware.png"
        val split = CoursewareText.split("""<p>a</p><img src="$src" alt="$alt"><p>b</p>""", hosts)

        val image = split.segments[1] as Segment.InternalImage
        assertEquals("a605e05fe4ad18233b5dff033dd1128e", image.fileId)
        assertEquals("Aufbau_Courseware.png", image.fileName)
        assertNull(image.alt)
    }

    @Test
    fun `images in tables and lists follow after the block`() {
        val html = """<p>a</p><ul><li><img src="https://x.example/1.png"></li></ul><p>b</p>"""
        val split = CoursewareText.split(html, hosts)

        assertEquals(1, split.segments.count { it is Segment.Html })
        assertTrue(split.segments.last() is Segment.ExternalImage)
    }

    @Test
    fun `a layout table reads as its cells in order, the picture where its cell was`() {
        // As on the tutorial page "Blöcke – Dokument": picture in the left cell, text in the right one.
        val html = "<p>Vorher</p><table><tbody><tr>" +
            """<td style="width:40%"><img src="sendfile.php?type=0&amp;file_id=$FILE_ID" alt="Dokument"></td>""" +
            "<td><p>Der Dokument-Block zeigt eine Datei.</p></td></tr></tbody></table><p>Nachher</p>"
        val split = CoursewareText.split(html, hosts)

        assertEquals(3, split.segments.size)
        assertTrue((split.segments[0] as Segment.Html).html.contains("Vorher"))
        assertEquals(FILE_ID, (split.segments[1] as Segment.InternalImage).fileId)
        val text = (split.segments[2] as Segment.Html).html
        assertTrue(text.indexOf("Der Dokument-Block") < text.indexOf("Nachher"))
        assertFalse(Regex("<\\s*/?\\s*(table|tbody|tr|td)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text))
    }

    @Test
    fun `a layout table with the picture on the right keeps the text first`() {
        val html = """<table><tr><td>Text</td><td><img src="https://x.example/1.png"></td></tr></table>"""
        val split = CoursewareText.split(html, hosts)

        assertEquals(listOf("Html", "ExternalImage"), split.segments.map { it::class.simpleName })
        assertEquals("<div>Text</div><div>", (split.segments[0] as Segment.Html).html)
    }

    @Test
    fun `a data table keeps its table and its picture follows after the block`() {
        val html = "<table><thead><tr><th>Begriff</th><th>Bild</th></tr></thead>" +
            """<tr><td>Eingabe</td><td><img src="https://x.example/1.png"></td></tr></table><p>b</p>"""
        val split = CoursewareText.split(html, hosts)

        assertEquals(1, split.segments.count { it is Segment.Html })
        assertEquals(html, (split.segments[0] as Segment.Html).html)
        assertTrue(split.segments.last() is Segment.ExternalImage)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            // No picture: a table without header cells may still hold data.
            "<table><tr><td>a</td><td>b</td></tr></table>",
            // More than three columns.
            """<table><tr><td><img src="https://x.example/1.png"></td><td>a</td><td>b</td><td>c</td></tr></table>""",
            // A caption marks a data table.
            """<table><caption>T</caption><tr><td><img src="https://x.example/1.png"></td><td>a</td></tr></table>""",
            // A table inside the table.
            "<table><tr><td><table><tr><td>a</td></tr></table></td>" +
                """<td><img src="https://x.example/1.png"></td></tr></table>""",
            // Never closed.
            """<table><tr><td><img src="https://x.example/1.png"></td><td>a</td></tr>""",
        ],
    )
    fun `other tables stay as they are`(html: String) {
        assertEquals(html, CoursewareLayoutTables.unwrap(html))
    }

    @Test
    fun `table tags in comments are not unwrapped`() {
        val html = """<!-- <table> --><p>a</p><!-- </table> --><img src="https://x.example/1.png">"""
        assertEquals(html, CoursewareLayoutTables.unwrap(html))
    }

    @Test
    fun `image tags in comments and scripts are ignored`() {
        val html = """<p>a</p><!-- <img src="https://x.example/1.png"> -->""" +
            """<script><img src="https://x.example/2.png"></script>"""
        val split = CoursewareText.split(html, hosts)
        assertTrue(split.segments.none { it !is Segment.Html })
    }

    @Test
    fun `the length limit applies before parsing`() {
        val html = "<p>" + "x".repeat(CoursewareText.MAX_HTML_LENGTH) + "</p><img src=\"https://x.example/a.png\">"
        val split = CoursewareText.split(html, hosts)

        assertTrue(split.truncated)
        assertEquals(1, split.segments.size)
        assertTrue((split.segments[0] as Segment.Html).html.length <= CoursewareText.MAX_HTML_LENGTH)
    }

    @Test
    fun `empty pieces between images are dropped`() {
        val split = CoursewareText.split("""<p><img src="https://x.example/a.png"></p>""", hosts)
        assertEquals(1, split.segments.size)
    }

    @Test
    fun `an image without src is no image`() {
        assertNull(CoursewareText.image(" alt=\"x\"", hosts))
    }

    private companion object {
        const val FILE_ID = "a605e05fe4ad18233b5dff033dd1128e"
    }
}
