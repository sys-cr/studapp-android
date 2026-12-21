// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * An academic semester. Mirrors the Stud.IP `semesters` JSON:API resource.
 *
 * @property id Stud.IP semester id.
 * @property title Full semester name.
 * @property orgId Organization the semester was synced from.
 */
data class Semester(
    val id: String,
    val title: String,
    /** Short form, e.g. "SoSe26". */
    val token: String,
    /** Official semester start (epoch seconds). */
    val begin: Long,
    /** Official semester end (epoch seconds). */
    val end: Long,
    /** Server flag: today falls in [begin, end]. */
    val isCurrent: Boolean,
    /** Hidden semesters are excluded from the picker. */
    val visible: Boolean,
    val orgId: String,
)

/** Picks the default semester for semester pickers and the enrolment list. */
object SemesterSelector {
    /**
     * Forward-looking pick for **picker UIs** (course catalogue, files list,
     * schedule). Mirrors iOS `SemesterSelector.defaultSemester` – a student
     * browsing the catalogue ahead of enrolment wants next semester pre-selected.
     * Priority:
     *   1. earliest upcoming visible semester (begin > now)
     *   2. the server-flagged current semester
     *   3. the latest visible semester
     * Returns null when there is no visible semester.
     */
    fun defaultSemester(semesters: List<Semester>, nowSeconds: Long): Semester? {
        val visible = semesters.filter { it.visible }
        visible.filter { it.begin > nowSeconds }.minByOrNull { it.begin }?.let { return it }
        visible.firstOrNull { it.isCurrent }?.let { return it }
        return visible.maxByOrNull { it.begin }
    }

    /**
     * Backward-looking pick for the **enrolment list** ("Meine Veranstaltungen").
     * This list shows what the user is taking *now*, so – unlike
     * [defaultSemester] – it must never jump ahead to a not-yet-started
     * semester (where the user is typically enrolled in 0–1 courses). Mirrors
     * iOS, where the courses tab uses the server-flagged current semester while
     * only the catalogue/files/schedule pickers use [defaultSemester].
     * Priority:
     *   1. the server-flagged current semester (`isCurrent`)
     *   2. the visible semester whose [begin, end] span contains now
     *   3. the latest already-begun visible semester (begin <= now)
     *   4. the latest visible semester (fallback for misconfigured lists)
     * Returns null when there is no visible semester.
     */
    fun currentSemester(semesters: List<Semester>, nowSeconds: Long): Semester? {
        val visible = semesters.filter { it.visible }
        visible.firstOrNull { it.isCurrent }?.let { return it }
        visible.firstOrNull { nowSeconds in it.begin..it.end }?.let { return it }
        visible.filter { it.begin <= nowSeconds }.maxByOrNull { it.begin }?.let { return it }
        return visible.maxByOrNull { it.begin }
    }
}
