// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.news

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import de.studapp2.open.core.domain.Activity
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.ActivityStreamClient
import de.studapp2.open.data.jsonapi.withoutProblemNotices
import kotlinx.coroutines.flow.first
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.parameter.parametersOf

/**
 * Periodic background check for new course content. Polls the Stud.IP
 * **activity stream** for the delta since the last poll; on new items posts a
 * local notification. The cheap, indexed delta query – explicitly NOT the
 * inperformant "Meine Veranstaltungen" icon path.
 *
 * On-device only: the OAuth token never leaves the Keystore, no server poller.
 * Fail-soft throughout so a background task never crash-loops.
 */
class NewsNotificationWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params),
    KoinComponent {

    private val sessionRepository: SessionStateRepository by inject()
    private val prefs: AppPreferences by inject()
    private val hiddenAuthors: HiddenAuthorRepository by inject()

    override suspend fun doWork(): Result {
        // Nobody is watching: a failure is not kept for the next time the app opens.
        withoutProblemNotices { suspendCatching { poll() } }
        return Result.success()
    }

    private suspend fun poll() {
        if (!prefs.backgroundSyncEnabled.first()) return
        val session = sessionRepository.currentSession() ?: return
        val notificationsOn = prefs.notificationsEnabled.first()

        // Open enrolments first, and regardless of the notification switch:
        // it ends the tracking of a course the person has long been a member
        // of. Only the notification is silenced, not the housekeeping.
        pollEnrolments(session, notify = notificationsOn)
        if (!notificationsOn) return

        val now = System.currentTimeMillis() / 1000
        val last = prefs.lastActivityPoll.first()
        // First run: only set the baseline so we never flood with backlog.
        if (last == 0L) {
            prefs.setLastActivityPoll(now)
            return
        }

        val client: ActivityStreamClient =
            getKoin().get { parametersOf(session.jsonApiBaseUrl, session.orgId) }
        val hidden = suspendCatching { hiddenAuthors.all(session.orgId) }.getOrDefault(emptyList())
            .mapTo(mutableSetOf()) { it.authorId }
        // Without an answer the next run asks for the same span again.
        val answered = client.newSince(last, now) ?: return
        val activities = withoutHiddenActors(answered, hidden)

        if (activities.isNotEmpty()) {
            val courseIds = activities.mapNotNull { it.courseId }.toSet()
            val courses: CourseRepository =
                getKoin().get { parametersOf(session.jsonApiBaseUrl, session.orgId) }
            NewsNotifier(applicationContext)
                .notifyNews(activities.size, courseIds, cachedCourseNames(courses, courseIds, session.orgId))
        }
        prefs.setLastActivityPoll(now)
    }

    /**
     * Reads the person's memberships for the courses whose enrolment is still
     * open and announces the places that came through ([EnrolmentPoller]).
     */
    private suspend fun pollEnrolments(session: SessionState, notify: Boolean) {
        val courses: CourseRepository =
            getKoin().get { parametersOf(session.jsonApiBaseUrl, session.orgId) }
        EnrolmentPoller(
            prefs = prefs,
            enrolledCourseIds = { courses.enrolledCourseIds(session.orgId) },
            // A sign-out during the run has removed the list already; writing it
            // back would resurrect the previous account's courses.
            stillSignedIn = { sessionRepository.currentSession()?.orgId == session.orgId },
            announce = { titles ->
                if (notify) NewsNotifier(applicationContext).notifyEnrolments(titles)
            },
        ).poll(session.orgId, System.currentTimeMillis() / 1000)
    }
}

/**
 * The display names of [courseIds] from the local course cache – no request.
 * A course the cache does not know is left out, and the notification then
 * counts instead of naming.
 */
internal suspend fun cachedCourseNames(courses: CourseRepository, courseIds: Set<String>, orgId: String): List<String> =
    courseIds.mapNotNull { id ->
        suspendCatching { courses.getCourseById(id, orgId) }.getOrNull()?.displayTitle?.takeIf { it.isNotBlank() }
    }

/** [activities] without those by people hidden on this device ([hiddenAuthorIds]). */
internal fun withoutHiddenActors(activities: List<Activity>, hiddenAuthorIds: Set<String>): List<Activity> =
    activities.filter { it.actorId == null || it.actorId !in hiddenAuthorIds }
