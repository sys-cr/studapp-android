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
import org.junit.jupiter.api.Test

/** A course's own picture is kept; Stud.IP's defaults are not a picture. */
class CourseAvatarMapperTest {

    private fun course(meta: JsonObject?) = JsonApiResourceObject(
        id = "c1",
        type = "courses",
        attributes = buildJsonObject { put("title", "Analysis") },
        meta = meta,
    )

    private fun avatar(vararg sizes: Pair<String, String>) = buildJsonObject {
        putJsonObject("avatar") { sizes.forEach { (size, url) -> put(size, url) } }
    }

    @Test
    fun `takes the medium picture first`() {
        val res = course(
            avatar(
                "small" to "https://x.local/pictures/course/c1_small.png",
                "medium" to "https://x.local/pictures/course/c1_medium.png",
            ),
        )
        assertEquals("https://x.local/pictures/course/c1_medium.png", res.toCourseEntity("org", "s1")!!.avatarUrl)
    }

    @Test
    fun `falls back to the small picture`() {
        val res = course(avatar("small" to "https://x.local/pictures/course/c1_small.png"))
        assertEquals("https://x.local/pictures/course/c1_small.png", res.toCourseEntity("org", "s1")!!.avatarUrl)
    }

    @Test
    fun `the default course and study group avatars are no picture`() {
        val nobody = course(avatar("medium" to "https://x.local/pictures/avatars/course/nobody_medium.png"))
        val group = course(avatar("medium" to "https://x.local/pictures/avatars/course/studygroup_medium.png"))
        assertNull(nobody.toCourseEntity("org", "s1")!!.avatarUrl)
        assertNull(group.toCourseEntity("org", "s1")!!.avatarUrl)
    }

    @Test
    fun `missing or malformed avatar data gives none`() {
        assertNull(course(null).toCourseEntity("org", "s1")!!.avatarUrl)
        assertNull(course(JsonObject(mapOf("avatar" to JsonPrimitive("x")))).toCourseEntity("org", "s1")!!.avatarUrl)
        assertNull(course(avatar("medium" to " ")).toCourseEntity("org", "s1")!!.avatarUrl)
    }
}
