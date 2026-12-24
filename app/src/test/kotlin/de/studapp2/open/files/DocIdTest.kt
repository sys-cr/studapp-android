// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.files

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DocIdTest {

    @Test
    fun `root encodes and parses`() {
        assertEquals("root", DocId.Root.encode())
        assertEquals(DocId.Root, DocId.parse("root"))
    }

    @Test
    fun `course round-trips`() {
        val id = DocId.Course(org = "nord", courseId = "c-123")
        assertEquals(id, DocId.parse(id.encode()))
    }

    @Test
    fun `folder round-trips`() {
        val id = DocId.FolderNode(org = "nord", courseId = "c-123", folderId = "f-9")
        assertEquals(id, DocId.parse(id.encode()))
    }

    @Test
    fun `file round-trips and keeps every path segment`() {
        val id = DocId.FileNode(org = "nord", courseId = "c-123", folderId = "f-9", fileId = "file-42")
        val parsed = DocId.parse(id.encode())
        assertEquals(id, parsed)
        require(parsed is DocId.FileNode)
        assertEquals("file-42", parsed.fileId)
        assertEquals("f-9", parsed.folderId)
    }

    @Test
    fun `file with no course keeps an empty course segment`() {
        val id = DocId.FileNode(org = "nord", courseId = "", folderId = "f-9", fileId = "file-42")
        assertEquals(id, DocId.parse(id.encode()))
    }

    @Test
    fun `unknown or malformed ids collapse to root`() {
        assertEquals(DocId.Root, DocId.parse(null))
        assertEquals(DocId.Root, DocId.parse(""))
        assertEquals(DocId.Root, DocId.parse("bogus"))
        assertEquals(DocId.Root, DocId.parse("course\u001Fonly-one-field"))
    }
}
