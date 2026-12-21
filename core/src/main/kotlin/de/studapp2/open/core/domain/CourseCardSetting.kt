// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * One card of the course page: its stable [key] plus whether it is shown.
 * The list order is the order on screen.
 *
 * The page has a fixed head – the course's name, its colour and the next
 * session – and below it this stack of cards. Everything in the stack can be
 * moved and switched off, for one course or for all of them.
 *
 * @property key Stable card identifier.
 * @property visible Whether the card is shown on the course page.
 */
data class CourseCardSetting(
    val key: String,
    val visible: Boolean,
)

/** The card keys, and the arrangement a course follows until someone changes it. */
object CourseCards {
    const val DESCRIPTION = "description"
    const val SCHEDULE_PLAN = "schedulePlan"
    const val ANNOUNCEMENTS = "announcements"
    const val LECTURERS = "lecturers"
    const val PARTICIPANTS = "participants"
    const val FILES = "files"
    const val BLUBBER = "blubber"
    const val TOOLS = "tools"

    /** Default order and visibility, the same as on iOS. */
    val DEFAULT: List<CourseCardSetting> = listOf(
        CourseCardSetting(DESCRIPTION, true),
        CourseCardSetting(SCHEDULE_PLAN, true),
        CourseCardSetting(ANNOUNCEMENTS, true),
        CourseCardSetting(LECTURERS, true),
        CourseCardSetting(PARTICIPANTS, true),
        CourseCardSetting(FILES, true),
        CourseCardSetting(BLUBBER, true),
        CourseCardSetting(TOOLS, true),
    )
}

/**
 * Reconciles a stored arrangement with the app's current [defaults]: keeps the
 * person's order and visibility, appends cards introduced since it was stored
 * (at their default visibility) and drops keys this build no longer knows.
 * Without it, an arrangement stored by an older build would hide every card
 * added since – on the page and in the sheet.
 */
fun List<CourseCardSetting>.mergedWithCardDefaults(
    defaults: List<CourseCardSetting> = CourseCards.DEFAULT,
): List<CourseCardSetting> {
    if (isEmpty()) return defaults
    val knownKeys = defaults.map { it.key }.toSet()
    val kept = filter { it.key in knownKeys }.distinctBy { it.key }
    return kept + defaults.filter { d -> kept.none { it.key == d.key } }
}

/**
 * The cards this course can fill, in the arranged order. A card without its
 * ground – no description, no chat channel, not teaching the course – is not
 * part of the arrangement, so it appears neither on the page nor in the sheet.
 */
fun List<CourseCardSetting>.courseCardCatalog(available: Set<String>): List<CourseCardSetting> =
    mergedWithCardDefaults().filter { it.key in available }

/** The same arrangement with [key] switched the other way. */
fun List<CourseCardSetting>.toggledCard(key: String): List<CourseCardSetting> =
    map { if (it.key == key) it.copy(visible = !it.visible) else it }

/**
 * The same arrangement with the two cards swapped. Written back into the full
 * order, so an arrangement made on a course that offers few cards keeps its
 * sense on one that offers more.
 */
fun List<CourseCardSetting>.swappedCards(first: String, second: String): List<CourseCardSetting> {
    val a = indexOfFirst { it.key == first }
    val b = indexOfFirst { it.key == second }
    if (a < 0 || b < 0) return this
    val swapped = toMutableList()
    swapped[a] = this[b]
    swapped[b] = this[a]
    return swapped
}
