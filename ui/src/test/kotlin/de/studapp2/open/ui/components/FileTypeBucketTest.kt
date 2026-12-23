// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Which icon category a file gets from the MIME type Stud.IP reports. */
class FileTypeBucketTest {

    @Test
    fun documentsGetTheirOwnCategory() {
        assertBucket(FileTypeBucket.PDF, "application/pdf", "application/x-pdf")
        assertBucket(
            FileTypeBucket.OFFICE_WORD,
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        )
        assertBucket(
            FileTypeBucket.OFFICE_EXCEL,
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        )
        assertBucket(
            FileTypeBucket.OFFICE_PPT,
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        )
        assertBucket(FileTypeBucket.ARCHIVE, "application/zip", "application/x-7z-compressed")
    }

    @Test
    fun mediaAndTextGoByTheTopLevelType() {
        assertBucket(FileTypeBucket.IMAGE, "image/png", "image/svg+xml")
        assertBucket(FileTypeBucket.AUDIO, "audio/mpeg")
        assertBucket(FileTypeBucket.VIDEO, "video/mp4")
        assertBucket(FileTypeBucket.TEXT, "text/plain", "text/csv")
    }

    @Test
    fun upperAndLowerCaseMakeNoDifference() {
        assertBucket(FileTypeBucket.PDF, "Application/PDF")
        assertBucket(FileTypeBucket.IMAGE, "IMAGE/JPEG")
    }

    @Test
    fun unknownTypesFallBackToTheGenericIcon() {
        assertBucket(FileTypeBucket.GENERIC, "", "application/octet-stream", "imagepng", "application/pdfx")
    }

    private fun assertBucket(expected: FileTypeBucket, vararg mimeTypes: String) {
        mimeTypes.forEach { assertEquals(expected, FileTypeBucket.from(it), it) }
    }
}
