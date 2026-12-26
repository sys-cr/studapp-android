// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/** An object or array where the app expects a plain value costs that value, not the whole answer. */
class OddAnswerMappingTest {

    enum class Mapper(val type: String, val map: (JsonApiResourceObject) -> Any?) {
        MEMBERSHIP("course-memberships", { listOf(it.membershipColorGroup(), it.teachingCourseId()) }),
        MEMBER("course-memberships", { it.courseMemberInfo(mapOf("1" to it.copy(type = "users"))) }),
        CATALOGUE("tree-node", { it.toCatalogueNode() }),
        COURSE("courses", { it.toCourseEntity("org", null) }),
        ANNOUNCEMENT("news", { it.toAnnouncementEntity("org") }),
        EVENT("course-events", { it.toEventEntity("org") }),
        USER_EVENT("course-events", { listOf(it.toUserEventEntity("org"), it.userEventColorGroup()) }),
        FOLDER("folders", { it.toFolderEntity("org", null, null) }),
        FILE("file-refs", { it.toFileRefEntity("org", "f", null) }),
        SLOT("seminar-cycle-dates", { it.toScheduleSlotEntity("org", "s") }),
        MESSAGE("messages", { it.toMessageEntity("org") }),
        PROFILE("users", { listOf(it.toUserProfile("org"), it.userDisplayName()) }),
        SEMESTER("semesters", { it.toSemesterEntity("org") }),
        THREAD("blubber-threads", { it.toBlubberThread("org") }),
        COMMENT("blubber-comments", { it.toBlubberComment("org", "t") }),
        DISCUSSION("forum-discussions", { it.toForumDiscussion("org", "c", emptyMap()) }),
        POSTING("forum-postings", { it.toForumPosting("org", "d", null) }),
    }

    /** Answers every key; [broken] with a nested value, the others with a plain one. */
    private class Fields(
        private val broken: String?,
        private val nested: JsonElement,
    ) : AbstractMap<String, JsonElement>() {
        private val clock = setOf("start", "end")
        val asked = mutableSetOf<String>()
        override val entries: Set<Map.Entry<String, JsonElement>> = emptySet()

        override fun get(key: String): JsonElement {
            asked += key
            return if (key == broken) nested else JsonPrimitive(if (key in clock) "10:15" else "1")
        }
    }

    private fun resource(type: String, fields: Fields): JsonApiResourceObject {
        val relationship = JsonObject(mapOf("data" to JsonObject(fields), "meta" to JsonObject(fields)))
        val anyRelationship = object : AbstractMap<String, JsonElement>() {
            override val entries: Set<Map.Entry<String, JsonElement>> = emptySet()
            override fun get(key: String) = relationship
        }
        return JsonApiResourceObject("1", type, JsonObject(fields), JsonObject(anyRelationship), JsonObject(fields))
    }

    @ParameterizedTest
    @EnumSource
    fun `a nested value is read as missing`(mapper: Mapper) {
        val plain = Fields(broken = null, nested = JsonPrimitive("1"))
        mapper.map(resource(mapper.type, plain))
        assertTrue(plain.asked.isNotEmpty(), "the mapper refused the resource")

        for (nested in listOf(JsonObject(emptyMap()), JsonArray(listOf(JsonObject(emptyMap()))))) {
            for (key in plain.asked) {
                assertDoesNotThrow({ mapper.map(resource(mapper.type, Fields(key, nested))) }, "$key = $nested")
            }
        }
    }
}
