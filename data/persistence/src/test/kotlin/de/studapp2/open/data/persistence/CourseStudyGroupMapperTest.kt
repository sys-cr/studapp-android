// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Locks in the study-group detection (same rule as iOS): `sem-class` id "99"
 * (with `include=sem-class`) or the default study-group avatar in `meta`.
 */
class CourseStudyGroupMapperTest {

    private fun course(semClassId: String? = null, avatarSmall: String? = null, linksOnlySemClass: Boolean = false) =
        JsonApiResourceObject(
            id = "c1",
            type = "courses",
            attributes = buildJsonObject {
                put("title", "Lerngruppe")
                put("course-type", JsonNull)
            },
            relationships = buildJsonObject {
                when {
                    semClassId != null -> putJsonObject("sem-class") {
                        putJsonObject("data") {
                            put("type", "sem-classes")
                            put("id", semClassId)
                        }
                    }
                    linksOnlySemClass -> putJsonObject("sem-class") {
                        putJsonObject("links") { put("related", "/jsonapi.php/v1/sem-classes/99") }
                    }
                }
            },
            meta = avatarSmall?.let { url ->
                buildJsonObject { putJsonObject("avatar") { put("small", url) } }
            },
        )

    @Test
    fun `sem-class 99 marks a study group`() {
        assertTrue(course(semClassId = "99").toCourseEntity("org", "s1")!!.isStudyGroup)
    }

    @Test
    fun `default study group avatar marks a study group without sem-class data`() {
        val res = course(avatarSmall = "https://x.local/pictures/avatars/course/studygroup_small.png?d=1")
        assertTrue(res.toCourseEntity("org", "s1")!!.isStudyGroup)
    }

    @Test
    fun `regular course with Lehre class and nobody avatar is not a study group`() {
        val res = course(semClassId = "1", avatarSmall = "https://x.local/pictures/avatars/course/nobody_small.png")
        assertFalse(res.toCourseEntity("org", "s1")!!.isStudyGroup)
    }

    @Test
    fun `links-only relationship and missing meta are not a study group`() {
        assertFalse(course(linksOnlySemClass = true).toCourseEntity("org", "s1")!!.isStudyGroup)
    }

    @Test
    fun `null avatar url is tolerated`() {
        val res = course().copy(meta = buildJsonObject { putJsonObject("avatar") { put("small", JsonNull) } })
        assertFalse(res.toCourseEntity("org", null)!!.isStudyGroup)
    }

    @Test
    fun `malformed meta avatar is tolerated`() {
        val res = course().copy(meta = JsonObject(mapOf("avatar" to JsonNull)))
        assertFalse(res.toCourseEntity("org", null)!!.isStudyGroup)
    }

    @Test
    fun `course list always includes sem-class and filters by semester when given`() {
        assertEquals(mapOf("include" to "sem-class", "filter[semester]" to "s1"), courseListParams("s1"))
        assertEquals(mapOf("include" to "sem-class"), courseListParams(""))
        assertEquals(mapOf("include" to "sem-class"), courseListParams(null))
    }
}
