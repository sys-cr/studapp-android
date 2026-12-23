// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * A Stud.IP course (Veranstaltung).
 *
 * @property id Stud.IP course id.
 * @property number Course number, often prefixed to the raw [title].
 * @property title Raw title as delivered by Stud.IP.
 * @property subtitle Optional subtitle.
 * @property description Optional description text.
 * @property courseType Course type label (e.g. lecture, seminar), if known.
 * @property location Room or place where the course takes place, if known.
 * @property semesterId Semester the course was listed for, or null when unknown.
 * @property orgId Organization the course was synced from.
 * @property colorGroup The user's Stud.IP course-colour group (0–8); the colour scheme
 *   supplies the tone. `null` when Stud.IP delivers none.
 * @property isStudyGroup Stud.IP study group (Studiengruppe) rather than a regular course.
 *   Study groups are not semester-bound and are listed in their own section.
 * @property colorChosen Whether the user picked [colorGroup] in the app. Such a
 *   choice stays on this device and the next sync does not overwrite it.
 */
data class Course(
    val id: String,
    val number: String?,
    val title: String,
    val subtitle: String?,
    val description: String?,
    val courseType: String?,
    val location: String?,
    val semesterId: String?,
    val orgId: String,
    val colorGroup: Int? = null,
    val isStudyGroup: Boolean = false,
    val colorChosen: Boolean = false,
    /** Picture the course set in Stud.IP; `null` when it shows the default. */
    val avatarUrl: String? = null,
) {
    /**
     * Display title with course-number prefix stripped.
     * Stud.IP prepends the course number (e.g. "INF-BA-004 Algorithmen")
     * – we show only the human-readable part.
     */
    val displayTitle: String
        get() {
            if (number.isNullOrBlank()) return title
            val prefix = number.trim()
            return title.removePrefix(prefix).trimStart().ifBlank { title }
        }
}

/**
 * A course list split into regular courses and study groups, each keeping the
 * input order. Regular courses come first in every list that shows both.
 */
data class CourseSections(
    val courses: List<Course>,
    val studyGroups: List<Course>,
) {
    /** Section headers are only shown once at least one study group exists. */
    val hasStudyGroups: Boolean get() = studyGroups.isNotEmpty()

    /** Regular courses followed by study groups. */
    val ordered: List<Course> get() = courses + studyGroups
}

/** Splits the list into regular courses and study groups (see [CourseSections]). */
fun List<Course>.toCourseSections(): CourseSections {
    val (groups, regular) = partition { it.isStudyGroup }
    return CourseSections(courses = regular, studyGroups = groups)
}
