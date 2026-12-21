// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The rules of the course page's arrangement: what a course offers, what
 * moving does, and what a stored arrangement means to a build that knows
 * other cards than the one that wrote it.
 */
class CourseCardSettingTest {
    private val catalog = setOf(
        CourseCards.DESCRIPTION,
        CourseCards.SCHEDULE_PLAN,
        CourseCards.ANNOUNCEMENTS,
        CourseCards.FILES,
        CourseCards.TOOLS,
    )

    @Test
    fun `the default arrangement matches the cards the page knows`() {
        assertEquals(
            listOf(
                "description",
                "schedulePlan",
                "announcements",
                "lecturers",
                "participants",
                "files",
                "blubber",
                "tools",
            ),
            CourseCards.DEFAULT.map { it.key },
        )
        assertTrue(CourseCards.DEFAULT.all { it.visible })
    }

    @Test
    fun `only the cards the course offers are arranged`() {
        val arranged = CourseCards.DEFAULT.courseCardCatalog(catalog)

        assertEquals(
            listOf("description", "schedulePlan", "announcements", "files", "tools"),
            arranged.map { it.key },
            "a course without lecturers shows no lecturers card",
        )
    }

    @Test
    fun `a hidden card keeps its place but leaves the page`() {
        val arrangement = CourseCards.DEFAULT.toggledCard(CourseCards.ANNOUNCEMENTS)

        val arranged = arrangement.courseCardCatalog(catalog)
        assertEquals(5, arranged.size, "the sheet still lists it")
        assertFalse(arranged.single { it.key == CourseCards.ANNOUNCEMENTS }.visible)
        assertEquals(
            listOf("description", "schedulePlan", "files", "tools"),
            arranged.filter { it.visible }.map { it.key },
        )
    }

    @Test
    fun `switching a card back on puts it where it was`() {
        val arrangement = CourseCards.DEFAULT
            .toggledCard(CourseCards.ANNOUNCEMENTS)
            .toggledCard(CourseCards.ANNOUNCEMENTS)

        assertEquals(CourseCards.DEFAULT, arrangement)
    }

    @Test
    fun `swapping two cards changes their order`() {
        val arrangement = CourseCards.DEFAULT.swappedCards(CourseCards.ANNOUNCEMENTS, CourseCards.SCHEDULE_PLAN)

        assertEquals(
            listOf("description", "announcements", "schedulePlan", "lecturers"),
            arrangement.map { it.key }.take(4),
        )
    }

    @Test
    fun `swapping a card the arrangement does not know changes nothing`() {
        assertEquals(CourseCards.DEFAULT, CourseCards.DEFAULT.swappedCards("crystalBall", CourseCards.FILES))
    }

    @Test
    fun `an arrangement keeps its sense on a course with more cards`() {
        // Arranged on a course without lecturers; the lecturers card has to
        // keep its place in the full order.
        val onFewCards = CourseCards.DEFAULT.courseCardCatalog(catalog)
        val arrangement = CourseCards.DEFAULT.swappedCards(onFewCards[3].key, onFewCards[2].key)

        assertEquals(CourseCards.DEFAULT.size, arrangement.size)
        assertTrue(arrangement.any { it.key == CourseCards.LECTURERS })
    }

    @Test
    fun `an unknown card is dropped and a new one appended`() {
        val stored = listOf(
            CourseCardSetting("crystalBall", true),
            CourseCardSetting(CourseCards.FILES, false),
        )

        val merged = stored.mergedWithCardDefaults()

        assertEquals(CourseCards.FILES, merged.first().key)
        assertFalse(merged.first().visible)
        assertEquals(CourseCards.DEFAULT.size, merged.size)
        assertTrue(merged.none { it.key == "crystalBall" })
    }

    @Test
    fun `an empty arrangement is the app's own`() {
        assertEquals(CourseCards.DEFAULT, emptyList<CourseCardSetting>().mergedWithCardDefaults())
    }
}
