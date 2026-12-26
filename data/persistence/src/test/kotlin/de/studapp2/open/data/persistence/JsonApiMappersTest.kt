// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Locks in the Stud.IP 6.2 wire-format mapping fixes. */
class JsonApiMappersTest {

    private fun toOne(type: String, id: String): JsonObject = buildJsonObject {
        putJsonObject("data") {
            put("type", type)
            put("id", id)
        }
    }

    @Test
    fun `announcement reads publication-end and course relationship`() {
        val res = JsonApiResourceObject(
            id = "n1",
            type = "news",
            attributes = buildJsonObject {
                put("title", "Klausurtermin")
                put("content", "<p>Hallo</p>")
                put("mkdate", "2025-04-01T00:00:00+02:00")
                put("publication-end", "2025-07-01T00:00:00+02:00")
            },
            relationships = buildJsonObject {
                put("course", toOne("courses", "c99"))
                put("user", toOne("users", "u7"))
            },
        )
        val e = res.toAnnouncementEntity("org")!!
        assertEquals("c99", e.courseId)
        assertEquals("u7", e.authorId)
        assertTrue(e.expire != null && e.expire!! > 0L, "publication-end must populate expire")
    }

    @Test
    fun `file-ref reads download-url from meta and is-readable`() {
        val res = JsonApiResourceObject(
            id = "f1",
            type = "file-refs",
            attributes = buildJsonObject {
                put("name", "Beispielcode.zip")
                put("mime-type", "application/zip")
                put("filesize", 1234L)
                put("is-downloadable", true)
                put("is-readable", false)
            },
            meta = buildJsonObject {
                put("download-url", "/sendfile.php?type=0&file_id=abc&file_name=Beispielcode.zip")
            },
        )
        val e = res.toFileRefEntity("org", folderId = "fold1", courseId = "c1")!!
        assertEquals("/sendfile.php?type=0&file_id=abc&file_name=Beispielcode.zip", e.downloadUrl)
        assertEquals(false, e.isReadable)
        assertEquals(true, e.isDownloadable)
    }

    @Test
    fun `event accepts course-events type and resolves course relationship`() {
        val res = JsonApiResourceObject(
            id = "e1",
            type = "course-events",
            attributes = buildJsonObject {
                put("title", "Vorlesung")
                put("start", 1_700_000_000L)
                put("end", 1_700_003_600L)
                put("is-cancelled", false)
            },
            relationships = buildJsonObject { put("course", toOne("courses", "c5")) },
        )
        val e = res.toEventEntity("org")!!
        assertEquals("c5", e.courseId)
        assertEquals(false, e.isCancelled)
    }

    @Test
    fun `message resolves sender relationship`() {
        val res = JsonApiResourceObject(
            id = "m1",
            type = "messages",
            attributes = buildJsonObject {
                put("subject", "Hi")
                put("message", "Body")
                put("is-read", false)
                put("mkdate", 1_700_000_000L)
            },
            relationships = buildJsonObject { put("sender", toOne("users", "u3")) },
        )
        val e = res.toMessageEntity("org")!!
        assertEquals("u3", e.senderId)
    }

    @Test
    fun `teachingCourseId returns course id only for teaching permissions`() {
        fun membership(perm: String) = JsonApiResourceObject(
            id = "m-$perm",
            type = "course-memberships",
            attributes = buildJsonObject { put("permission", perm) },
            relationships = buildJsonObject { put("course", toOne("courses", "c-$perm")) },
        )
        assertEquals("c-dozent", membership("dozent").teachingCourseId())
        assertEquals("c-tutor", membership("tutor").teachingCourseId())
        assertNull(membership("autor").teachingCourseId())
        assertNull(membership("user").teachingCourseId())
    }

    @Test
    fun `a time no calendar holds counts as unknown`() {
        for (odd in listOf(JsonPrimitive(Long.MAX_VALUE), JsonPrimitive(Long.MIN_VALUE), JsonPrimitive("soon"))) {
            assertEquals(0L, epochSeconds(odd), "$odd")
        }
        assertEquals(253_402_300_799, epochSeconds(JsonPrimitive("9999-12-31T23:59:59Z")))
    }

    @Test
    fun `to-one relationship helper tolerates missing data`() {
        val res = JsonApiResourceObject(
            id = "n2",
            type = "news",
            attributes = buildJsonObject {
                put("title", "X")
                put("content", "")
            },
        )
        val e = res.toAnnouncementEntity("org")!!
        assertNull(e.courseId)
        assertNull(e.authorId)
    }
}
