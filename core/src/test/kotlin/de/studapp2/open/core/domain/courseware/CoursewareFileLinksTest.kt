// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import de.studapp2.open.core.domain.courseware.CoursewareFileLinks.InstanceFile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class CoursewareFileLinksTest {
    private val hosts = setOf("studip.example.org")
    private val id = "a605e05fe4ad18233b5dff033dd1128e"

    @ParameterizedTest
    @ValueSource(
        strings = [
            // As Stud.IP's editor writes it: relative to the instance base, no leading slash.
            "sendfile.php?type=0&file_id=a605e05fe4ad18233b5dff033dd1128e&file_name=Aufbau_Courseware.png",
            "/sendfile.php?type=0&file_id=a605e05fe4ad18233b5dff033dd1128e&file_name=Aufbau_Courseware.png",
            "/studip/sendfile.php?type=0&file_id=a605e05fe4ad18233b5dff033dd1128e&file_name=Aufbau_Courseware.png",
            "https://studip.example.org/sendfile.php?type=0&file_id=a605e05fe4ad18233b5dff033dd1128e" +
                "&file_name=Aufbau_Courseware.png",
            "HTTPS://STUDIP.EXAMPLE.ORG/studip/sendfile.php?file_name=Aufbau_Courseware.png" +
                "&force_download=1&file_id=a605e05fe4ad18233b5dff033dd1128e",
        ],
    )
    fun `the editor's forms of a sendfile address are instance files`(src: String) {
        assertEquals(InstanceFile(id, "Aufbau_Courseware.png"), CoursewareFileLinks.sendfile(src, hosts))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "//studip.example.org/sendfile.php?file_id=a605e05fe4ad18233b5dff033dd1128e",
            "https://evil.example.com/sendfile.php?file_id=a605e05fe4ad18233b5dff033dd1128e",
            "https://user@studip.example.org/sendfile.php?file_id=a605e05fe4ad18233b5dff033dd1128e",
            "ftp://studip.example.org/sendfile.php?file_id=a605e05fe4ad18233b5dff033dd1128e",
            "javascript:sendfile.php?file_id=a605e05fe4ad18233b5dff033dd1128e",
            "sendfile.php.evil?file_id=a605e05fe4ad18233b5dff033dd1128e",
            "xsendfile.php?file_id=a605e05fe4ad18233b5dff033dd1128e",
            "sendfile.php/?file_id=a605e05fe4ad18233b5dff033dd1128e",
            "sendfile.php?file_id=a605e05fe4ad18233b5dff033dd1128e&file_id=b605e05fe4ad18233b5dff033dd1128e",
            "sendfile.php?file_id=a605e05fe4ad18233b5dff033dd1128",
            "sendfile.php?type=0",
            "?file_id=a605e05fe4ad18233b5dff033dd1128e",
        ],
    )
    fun `anything else is no instance file`(src: String) {
        assertNull(CoursewareFileLinks.sendfile(src, hosts))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "https://studip.example.org/jsonapi.php/v1/file-refs/a605e05fe4ad18233b5dff033dd1128e",
            "https://studip.example.org/jsonapi.php/v1/file-refs/a605e05fe4ad18233b5dff033dd1128e/content",
            "/studip/jsonapi.php/v1/file-refs/a605e05fe4ad18233b5dff033dd1128e/",
            "jsonapi.php/v1/file-refs/a605e05fe4ad18233b5dff033dd1128e/content",
        ],
    )
    fun `file-refs addresses are file links`(href: String) {
        assertEquals(InstanceFile(id, null), CoursewareFileLinks.link(href, hosts))
    }

    @Test
    fun `a sendfile link keeps its file name`() {
        val href = "sendfile.php?force_download=1&type=0&file_id=$id&file_name=Skript%20WS.pdf"
        assertEquals(InstanceFile(id, "Skript WS.pdf"), CoursewareFileLinks.link(href, hosts))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "https://evil.example.com/jsonapi.php/v1/file-refs/a605e05fe4ad18233b5dff033dd1128e",
            "https://studip.example.org/jsonapi.php/v1/file-refs/a605e05fe4ad18233b5dff033dd1128e/other",
            "https://studip.example.org/jsonapi.php/v1/folders/a605e05fe4ad18233b5dff033dd1128e",
            "https://studip.example.org/dispatch.php/course/files",
            "mailto:file-refs/a605e05fe4ad18233b5dff033dd1128e",
        ],
    )
    fun `other links are no file links`(href: String) {
        assertNull(CoursewareFileLinks.link(href, hosts))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "sendfile.php?type=0&file_id=a605e05fe4ad18233b5dff033dd1128e&file_name=Aufbau_Courseware.png",
            "https://studip.example.org/sendfile.php?file_id=a605e05fe4ad18233b5dff033dd1128e",
            "/studip/pictures/aufbau.png",
            "www.example.org",
            "data:image/png;base64,AAAA",
            " ",
        ],
    )
    fun `an alt that repeats an address is no caption`(alt: String) {
        val src = "sendfile.php?type=0&file_id=$id&file_name=Aufbau_Courseware.png"
        assertNull(CoursewareFileLinks.caption(alt, src))
    }

    @ParameterizedTest
    @ValueSource(strings = ["Aufbau der Courseware", "Aufbau_Courseware.png", "Abb. 1: Aufbau", "Ablauf (vgl. S. 3)"])
    fun `a description stays a caption`(alt: String) {
        assertEquals(alt, CoursewareFileLinks.caption(alt, "sendfile.php?file_id=$id"))
    }

    @Test
    fun `the extension chooses the icon's type`() {
        assertEquals("application/pdf", CoursewareFileLinks.mimeTypeOf("Skript.PDF"))
        assertEquals("image/png", CoursewareFileLinks.mimeTypeOf("Aufbau_Courseware.png"))
        assertNull(CoursewareFileLinks.mimeTypeOf("README"))
        assertNull(CoursewareFileLinks.mimeTypeOf(null))
    }
}
