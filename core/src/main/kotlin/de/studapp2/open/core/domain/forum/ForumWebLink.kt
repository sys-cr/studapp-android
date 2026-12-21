// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.forum

/**
 * The page of a course's forum in the Stud.IP web, relative to the
 * installation root. Stud.IP 6.1 replaced the forum and its address.
 */
object ForumWebLink {
    /** Null when [courseId] is not a plain id, so nothing else ends up in an address. */
    fun path(courseId: String, studipVersion: String?): String? {
        if (!COURSE_ID.matches(courseId)) return null
        val page = if (hasRedesignedForum(studipVersion)) "topics" else "index"
        return "dispatch.php/course/forum/$page?cid=$courseId"
    }

    /**
     * Whether the site has the forum of Stud.IP 6.1, the first one the app can
     * read. An unknown version counts as new; asking the forum then tells.
     */
    fun hasRedesignedForum(version: String?): Boolean {
        val match = VERSION.find(version.orEmpty()) ?: return true
        val major = match.groupValues[1].toIntOrNull() ?: return true
        val minor = match.groupValues[2].toIntOrNull() ?: return true
        return major > MAJOR || (major == MAJOR && minor >= MINOR)
    }

    private const val MAJOR = 6
    private const val MINOR = 1
    private val VERSION = Regex("^([0-9]{1,4})\\.([0-9]{1,4})")
    private val COURSE_ID = Regex("^[A-Za-z0-9_-]{1,64}$")
}
