// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class NextSessionTest {

    private fun session(id: String, hour: Long, cancelled: Boolean = false) = Event(
        id = id, title = id, description = null, start = hour * 3600, end = hour * 3600 + 5400,
        location = null, courseId = null, eventType = null, orgId = "org", isCancelled = cancelled,
    )

    @Test
    fun `a cancelled session never becomes the next one`() {
        val (next, others) = listOf(session("a", 1, cancelled = true), session("b", 2), session("c", 3))
            .splitNextSession()

        assertEquals("b", next?.id)
        assertEquals(listOf("a", "c"), others.map { it.id })
    }

    @Test
    fun `with every session cancelled there is no next one`() {
        val (next, others) = listOf(session("a", 1, cancelled = true)).splitNextSession()

        assertNull(next)
        assertEquals(listOf("a"), others.map { it.id })
    }
}
