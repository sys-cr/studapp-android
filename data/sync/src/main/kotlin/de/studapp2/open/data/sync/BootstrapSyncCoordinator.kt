// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync

import android.util.Log
import de.studapp2.open.core.domain.SemesterSelector
import de.studapp2.open.core.repository.AnnouncementRepository
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.EventRepository
import de.studapp2.open.core.repository.MessageRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.SemesterDao
import de.studapp2.open.data.persistence.entity.SemesterEntity
import de.studapp2.open.data.persistence.toSemesterEntity
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Fetches the minimum set of data needed to show the home screen on cold start.
 *
 * Stud.IP requires the real user id (from `/users/me`) for the per-user
 * collections – the literal "me" only works for the `/users/me` resource itself,
 * not its sub-routes; the repositories resolve it through the client's cached
 * `/users/me`. We sync semesters to pick the **current** one (the enrolment
 * list is backward-looking – never default to a not-yet-started semester), then
 * fetch that semester's courses via the shared [CourseRepository] sync + the
 * user's announcements via the shared [AnnouncementRepository] aggregation.
 */
class BootstrapSyncCoordinator(
    private val jsonApiClient: JsonApiClient,
    private val courseRepository: CourseRepository,
    private val announcementRepository: AnnouncementRepository,
    private val semesterDao: SemesterDao,
    private val eventRepository: EventRepository,
    private val messageRepository: MessageRepository,
) {
    suspend fun bootstrap(semesterId: String, orgId: String) = coroutineScope {
        // Semesters first – the default semester scopes the course fetch.
        val resolvedSemesterId = suspendCatching {
            val fresh = mutableListOf<SemesterEntity>()
            jsonApiClient.paginate("/semesters") { res -> res.toSemesterEntity(orgId) }
                .collect { fresh.addAll(it) }
            if (fresh.isNotEmpty()) semesterDao.replaceAllForOrg(orgId, fresh)
            val now = System.currentTimeMillis() / 1000
            SemesterSelector.currentSemester(fresh.map { it.toDomain() }, now)?.id
        }.onFailure { logFailure("semester", it) }
            .getOrNull() ?: semesterId.ifBlank { null }

        val courses = async {
            // Delegates to the shared course sync (study-group flag, colour group
            // and the semester's membership), so bootstrap and the Courses tab
            // write courses the same way. Refreshes the current semester's
            // membership, which the Home pin editor reads.
            suspendCatching { courseRepository.syncCoursesForSemester(resolvedSemesterId.orEmpty(), orgId) }
                .onFailure { logFailure("course", it) }
        }

        val announcements = async {
            // Delegates to the shared aggregation (global feed + per-course news),
            // the single source of truth so bootstrap and the Ankündigungen tab
            // never drift. Resolves its own user id internally.
            suspendCatching { announcementRepository.syncAnnouncements(orgId) }
                .onFailure { logFailure("announcement", it) }
        }

        // Events pre-warm the Home "next events" widget AND the Schedule week grid
        // (the recurring slots derive from the event set), so a single sync covers
        // both. Messages pre-warm the Home recent-messages widget + inbox.
        val events = async {
            suspendCatching { eventRepository.syncEvents(orgId) }.onFailure { logFailure("event", it) }
        }
        val messages = async {
            suspendCatching { messageRepository.syncMessages(orgId) }.onFailure { logFailure("message", it) }
        }

        courses.await()
        announcements.await()
        events.await()
        messages.await()
    }

    /**
     * Logs a sync failure breadcrumb without leaking PII: only the exception type
     * is recorded, never its message (which may embed a request URL or payload).
     */
    private fun logFailure(stage: String, t: Throwable) {
        Log.w("BootstrapSync", "$stage sync failed: ${t::class.simpleName}")
    }
}
