// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import de.studapp2.open.core.domain.courseware.CoursewareFileKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class CoursewareFileLinkTest {
    private val hosts = setOf("studip.example.org")
    private val id = "a605e05fe4ad18233b5dff033dd1128e"
    private val opened = mutableListOf<Pair<String, CoursewareFileKind?>>()
    private val resolve = coursewareFileLink(hosts) { fileId, kind -> opened += fileId to kind }

    @Test
    fun `a relative sendfile link opens the file in the app with its type`() {
        val link = resolve("sendfile.php?force_download=1&type=0&file_id=$id&file_name=Skript.pdf")!!
        assertEquals("application/pdf", link.mimeType)

        link.onOpen()
        assertEquals(listOf(id to CoursewareFileKind.Download), opened)
    }

    @Test
    fun `media keep their kind and a file-refs link has the generic icon`() {
        resolve("https://studip.example.org/sendfile.php?file_id=$id&file_name=Vortrag.mp4")!!.onOpen()
        val fileRef = resolve("https://studip.example.org/jsonapi.php/v1/file-refs/$id/content")!!
        fileRef.onOpen()

        assertNull(fileRef.mimeType)
        assertEquals(listOf(id to CoursewareFileKind.Video, id to CoursewareFileKind.Download), opened)
    }

    @Test
    fun `foreign and ordinary links stay links`() {
        assertNull(resolve("https://evil.example.com/sendfile.php?file_id=$id"))
        assertNull(resolve("https://studip.example.org/dispatch.php/course/overview"))
        assertNull(resolve("//studip.example.org/sendfile.php?file_id=$id"))
    }

    @Test
    fun `audio keeps its size limit`() {
        assertEquals(CoursewareFileKind.Audio, fileKindOf("audio/mpeg"))
        assertEquals(CoursewareFileKind.Download, fileKindOf(null))
    }
}
