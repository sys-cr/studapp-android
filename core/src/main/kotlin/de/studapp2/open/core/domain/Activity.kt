// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * One Stud.IP activity – a denormalized "what happened" feed item.
 *
 * This is the **cheap** source for new-content detection: the activity stream is
 * one indexed delta query over all of the user's courses. It explicitly replaces
 * the inperformant per-course-per-tool "Meine Veranstaltungen" icon path
 * (`MyRealmModel::getIconNavigation`, N×M per page load) for the
 * news-notification trigger.
 *
 * @property id Stud.IP activity id.
 * @property title Short headline of the activity, if provided.
 * @property content Activity body text, if provided.
 * @property verb Action performed on the object (e.g. created, edited), if provided.
 */
data class Activity(
    val id: String,
    /** `context_id` when the activity's context is a course; null otherwise. */
    val courseId: String?,
    val title: String?,
    val content: String?,
    /** Lowercased provider type: `news` / `documents` / `wiki` / `schedule` / … */
    val activityType: String?,
    val verb: String?,
    /** Epoch seconds (parsed from the ISO-8601 `mkdate`). */
    val mkdate: Long,
    /** Stud.IP user id of the person who acted; null for the system or an anonymous actor. */
    val actorId: String? = null,
)
