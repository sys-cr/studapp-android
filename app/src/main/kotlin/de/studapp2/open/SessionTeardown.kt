// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.util.Log
import de.studapp2.open.core.domain.courseware.CoursewareSessionCache
import de.studapp2.open.core.repository.FileTreeSyncSession
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.data.auth.AuthService
import de.studapp2.open.data.jsonapi.JsonApiClientProvider
import de.studapp2.open.data.persistence.AppDatabase
import de.studapp2.open.data.persistence.clearAllTablesOffMain
import de.studapp2.open.data.persistence.deleteCacheDirectories
import de.studapp2.open.data.persistence.repository.EnrolledCourseIdsCache
import de.studapp2.open.data.persistence.repository.MessageReadMarks
import de.studapp2.open.data.sync.forum.OpenForumReplies
import de.studapp2.open.feature.files.FILES_OPEN_CACHE_DIR
import de.studapp2.open.feature.files.SCAN_CACHE_DIR
import kotlinx.coroutines.CancellationException
import java.io.File

/**
 * The one teardown path behind both sign-out and the erase-all-local-data
 * privacy action, so the two cannot drift apart and leave different remnants.
 *
 * The order is deliberate:
 *  0. stop the producers – the background poll and every coroutine enlisted in
 *     [SessionWork] (sync, file crawls) are cancelled and
 *     waited for, so nothing still underway writes rows back after the wipe;
 *  1. tokens next – once they are gone nothing can pull fresh data back into
 *     the stores that are about to be cleared; where the site names a
 *     revocation endpoint, the deleted refresh token is then revoked there,
 *     best effort and bounded in time;
 *  2. database and preferences – the derived copies of the same personal
 *     data (the database includes the delta-sync stamps, so the next sign-in
 *     starts with a full fetch), and the planned session reminders, which
 *     carry course titles and rooms;
 *  3. cache directories – shared exports, rosters, calendar files and files
 *     fetched for the system file browser;
 *  4. in-memory caches – the shared API clients hold the resolved user id;
 *     then what lives outside the stores: the image loader's chat pictures and
 *     posted notifications (file names);
 *  5. the home-screen widgets, once their source is empty – they read Room and
 *     the session live, but keep their last rendering until something asks them
 *     to draw again, which otherwise happens on their own schedule;
 *  6. the session row last, because it is what the UI observes: dropping it
 *     earlier routes to the login screen while the wipe is still running.
 *
 * Every step runs even if an earlier one failed, and each failure is reported
 * (step name only, never content) instead of being swallowed.
 */
// One parameter per step's seam: bundling them would hide the order this class
// exists to keep, which is why the constructor exceeds the detekt cap.
@Suppress("LongParameterList")
class SessionTeardown(
    private val database: AppDatabase,
    private val authService: AuthService,
    private val clearAccountPreferences: suspend () -> Unit,
    private val forgetConfirmedNotices: suspend () -> Unit = {},
    private val deviceSurfaces: DeviceSurfaces,
    private val cacheRoot: File,
    private val memoryCaches: SessionMemoryCaches,
    private val sessionRepository: SessionStateRepository,
    private val clearDeviceTraces: suspend () -> Unit = {},
    private val sessionWork: SessionWork = SessionWork(),
    private val logWarning: (String) -> Unit = { Log.w(TAG, it) },
) {

    /**
     * Runs the full teardown for [orgId] (null when the session could not be
     * read; the token step clears every org either way). Returns the
     * names of the steps that failed; empty means a clean wipe.
     *
     * [eraseAll] is the privacy action: it also forgets which operator notices
     * were confirmed. A sign-out keeps that, so signing in again does not ask
     * for an unchanged notice a second time.
     */
    suspend fun run(orgId: String?, eraseAll: Boolean = false): List<String> {
        val failed = mutableListOf<String>()
        suspend fun step(name: String, body: suspend () -> Unit) {
            runCatching { body() }.onFailure {
                // A cancelled teardown must stop, not be recorded as a failed step.
                if (it is CancellationException) throw it
                failed += name
                logWarning("$name step failed: ${it::class.simpleName}")
            }
        }

        step(STEP_PRODUCERS) {
            // A coroutine still running at the timeout could write after the
            // wipe; report it instead of claiming a clean one.
            check(sessionWork.endAndJoin()) { "session work did not stop in time" }
        }
        try {
            step(STEP_TOKENS) {
                // Those of every org on the device: a failed session read never
                // leaves recoverable ones. Telling the site is best effort, a
                // failed revocation is no failed step.
                authService.clearAllSessions(orgId).forEach { authService.revoke(it) }
            }
            step(STEP_DATABASE) { database.clearAllTablesOffMain() }
            step(STEP_REMINDERS) { deviceSurfaces.clearReminders() }
            step(STEP_PREFERENCES) {
                clearAccountPreferences()
                if (eraseAll) forgetConfirmedNotices()
            }
            step(STEP_CACHES) { deleteCacheDirectories(cacheRoot, CACHE_DIRS) }
            step(STEP_MEMORY) { memoryCaches.clear() }
            step(STEP_DEVICE_TRACES) { clearDeviceTraces() }
            step(STEP_WIDGETS) { deviceSurfaces.refreshHomeWidgets() }
            step(STEP_SESSION) { sessionRepository.clear() }
        } finally {
            // Everything of the ended session is stopped or wiped; the next
            // sign-in may start work again.
            sessionWork.reopen()
        }
        return failed
    }

    // Internal rather than private so a test can hold the cache list against the
    // directories the app actually writes personal content to.
    internal companion object {
        const val TAG = "SessionTeardown"
        const val STEP_PRODUCERS = "producers"
        const val STEP_TOKENS = "tokens"
        const val STEP_DATABASE = "database"
        const val STEP_REMINDERS = "reminders"
        const val STEP_PREFERENCES = "preferences"
        const val STEP_CACHES = "caches"
        const val STEP_MEMORY = "memory-caches"
        const val STEP_DEVICE_TRACES = "device-traces"
        const val STEP_WIDGETS = "home-widgets"
        const val STEP_SESSION = "session"

        // Every cache directory the app shares personal content through:
        // provider downloads, data/schedule exports and rosters, calendar files,
        // the copies handed to an external viewer when a file is opened, and
        // photographed scan pages with the PDF made from them.
        val CACHE_DIRS = listOf("files_provider", "export", "calendar", FILES_OPEN_CACHE_DIR, SCAN_CACHE_DIR)
    }
}

/**
 * What the app shows outside itself: the home-screen widget, which must draw
 * again once the data is gone, and the reminders scheduled before sessions.
 */
class DeviceSurfaces(
    val refreshHomeWidgets: suspend () -> Unit,
    val clearReminders: suspend () -> Unit,
)

/**
 * The in-memory caches that outlive a session: the shared API clients hold the
 * resolved user id, the enrolled course ids belong to the departing account,
 * a problem notice is about one of its requests, and what is still to be sent
 * to the server was read and written by it.
 */
class SessionMemoryCaches(
    private val jsonApiClients: JsonApiClientProvider,
    private val fileTreeSession: FileTreeSyncSession,
    private val enrolledCourseIds: EnrolledCourseIdsCache,
    private val courseware: CoursewareSessionCache,
    private val serverProblems: ServerProblemReporter,
    private val messageReadMarks: MessageReadMarks,
    private val openForumReplies: OpenForumReplies,
) {
    fun clear() {
        jsonApiClients.clear()
        fileTreeSession.clear()
        enrolledCourseIds.clear()
        courseware.clear()
        serverProblems.clear()
        messageReadMarks.clear()
        openForumReplies.clear()
    }
}
