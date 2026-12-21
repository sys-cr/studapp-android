// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SessionReminderPlanTest {

    private val now = 1_800_000_000L
    private val hour = 3_600L

    private fun session(
        id: String,
        startsIn: Long,
        title: String = "Mediävistik II",
        location: String? = "A310",
        cancelled: Boolean = false,
    ) = Event(
        id = id, title = title, description = null, start = now + startsIn, end = now + startsIn + 5_400,
        location = location, courseId = null, eventType = null, orgId = "nord", isCancelled = cancelled,
    )

    @Test
    fun `fires the lead time before the start`() {
        val plan = SessionReminderPlan.reminders(listOf(session("a", 2 * hour)), now, SessionReminderLeadTime.Minutes30)

        assertEquals(listOf("a"), plan.map { it.eventId })
        assertEquals(now + 90 * 60, plan.single().fireAt)
        assertEquals("A310", plan.single().location)
    }

    @Test
    fun `skips cancelled sessions`() {
        val plan = SessionReminderPlan.reminders(
            listOf(session("a", 2 * hour, cancelled = true)),
            now,
            SessionReminderLeadTime.Minutes10,
        )

        assertTrue(plan.isEmpty())
    }

    @Test
    fun `skips sessions whose reminder time has passed`() {
        val plan = SessionReminderPlan.reminders(
            listOf(session("soon", 20 * 60), session("later", 2 * hour)),
            now,
            SessionReminderLeadTime.Minutes30,
        )

        assertEquals(listOf("later"), plan.map { it.eventId })
    }

    @Test
    fun `plans only two weeks ahead`() {
        val plan = SessionReminderPlan.reminders(
            listOf(session("in", 13 * 24 * hour), session("out", 15 * 24 * hour)),
            now,
            SessionReminderLeadTime.Hour1,
        )

        assertEquals(listOf("in"), plan.map { it.eventId })
    }

    @Test
    fun `caps the plan and keeps the earliest`() {
        val events = (79 downTo 0).map { session("e$it", hour + it * hour) }

        val plan = SessionReminderPlan.reminders(events, now, SessionReminderLeadTime.Minutes10)

        assertEquals(SessionReminderPlan.MAX_COUNT, plan.size)
        assertEquals("e0", plan.first().eventId)
        assertEquals(plan.map { it.fireAt }.sorted(), plan.map { it.fireAt })
    }

    @Test
    fun `cleans the title and drops a blank location`() {
        val plan = SessionReminderPlan.reminders(
            listOf(session("a", 2 * hour, title = "Vorlesung: MASS26.774 Mathe", location = " ")),
            now,
            SessionReminderLeadTime.Minutes30,
        )

        assertEquals(EventTitleCleaner.clean("Vorlesung: MASS26.774 Mathe"), plan.single().title)
        assertNull(plan.single().location)
    }

    @Test
    fun `plans a session only once`() {
        val plan = SessionReminderPlan.reminders(
            listOf(session("a", 2 * hour), session("a", 2 * hour)),
            now,
            SessionReminderLeadTime.Minutes30,
        )

        assertEquals(1, plan.size)
    }

    @Test
    fun `an unknown stored lead time reads as thirty minutes`() {
        assertEquals(SessionReminderLeadTime.Hour1, SessionReminderLeadTime.fromMinutes(60))
        assertEquals(SessionReminderLeadTime.Minutes30, SessionReminderLeadTime.fromMinutes(7))
        assertEquals(SessionReminderLeadTime.Minutes30, SessionReminderLeadTime.fromMinutes(null))
    }
}
