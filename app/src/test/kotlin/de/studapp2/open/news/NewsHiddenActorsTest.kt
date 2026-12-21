// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.news

import de.studapp2.open.core.domain.Activity
import org.junit.Assert.assertEquals
import org.junit.Test

/** A person hidden on this device does not trigger news notifications either. */
class NewsHiddenActorsTest {

    @Test
    fun `activities of hidden people are not reported`() {
        val activities = listOf(
            activity("a", actor = "u-hidden"),
            activity("b", actor = "u-other"),
            activity("c", actor = null),
        )

        assertEquals(listOf("b", "c"), withoutHiddenActors(activities, setOf("u-hidden")).map { it.id })
        assertEquals(activities, withoutHiddenActors(activities, emptySet()))
    }

    private fun activity(id: String, actor: String?) = Activity(
        id = id,
        courseId = "c1",
        title = null,
        content = null,
        activityType = "news",
        verb = "created",
        mkdate = 0,
        actorId = actor,
    )
}
