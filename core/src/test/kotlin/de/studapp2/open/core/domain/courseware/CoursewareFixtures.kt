// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** The answers recorded from the local Stud.IP 6.2 (host neutralised), see contract/courseware. */
internal object CoursewareFixtures {
    fun document(name: String): JsonObject {
        val text = requireNotNull(javaClass.getResource("/contract/courseware/$name")) { name }.readText()
        return Json.parseToJsonElement(text).jsonObject
    }

    fun data(name: String): List<JsonObject> = (document(name)["data"] as JsonArray).map { it.jsonObject }

    fun included(name: String): List<JsonObject> =
        (document(name)["included"] as? JsonArray).orEmpty().map { it.jsonObject }

    fun units(): List<CoursewareUnit> = CoursewareDecoder.units(data("units.json"), included("units.json"))

    fun tree(unitIndex: Int = 0): CoursewareTree {
        val unit = units()[unitIndex]
        val root =
            CoursewareElement(unit.rootId, unit.title, 0, null, unit.rootCanVisit, CoursewarePurpose.Content, false)
        return CoursewareDecoder.tree(unit.id, root, data("descendants-unit${unitIndex + 1}.json"), more = false)
    }

    fun page(name: String): CoursewarePage {
        val doc = document(name)
        return requireNotNull(CoursewareDecoder.page(doc["data"]!!.jsonObject, included(name)))
    }
}
