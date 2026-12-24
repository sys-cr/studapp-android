// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.Event
import kotlinx.coroutines.flow.Flow

/** Cached access to calendar events. */
interface EventRepository {
    /** Observes cached events within the given epoch-seconds range. */
    fun getEventsInRange(startEpoch: Long, endEpoch: Long, orgId: String): Flow<List<Event>>

    /** Observes the cached events of one course. */
    fun getEventsForCourse(courseId: String, orgId: String): Flow<List<Event>>

    /**
     * Fetches the user's events from the server into the cache. Throws when a
     * part of them could not be fetched; what arrived is stored all the same.
     */
    suspend fun syncEvents(orgId: String)

    /** Pulls a single course's events (`/courses/{id}/events`) into the cache (CourseDetail Ablaufplan). */
    suspend fun syncCourseEvents(courseId: String, orgId: String)
}
