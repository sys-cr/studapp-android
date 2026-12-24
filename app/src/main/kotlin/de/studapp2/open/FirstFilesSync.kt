// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.FileRepository
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.minutes

/**
 * Fetches the files of the current semester's courses while none are stored, so
 * the files tile on the home cover fills after a sign-in without a visit to the
 * Files tab. Once files are stored it does nothing: a crawl over every course is
 * too much for each start.
 */
internal class FirstFilesSync(
    private val orgId: String,
    private val files: FileRepository,
    private val preferences: AppPreferences,
    private val currentCourses: Flow<List<Course>>,
) {
    private val _running = MutableStateFlow(false)

    /** True while the files are being fetched; an empty tile then says so. */
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /** Waits for the course list, which the bootstrap fetches, then pulls each course's files. */
    suspend fun run() {
        if (!isNeeded() || !_running.compareAndSet(expect = false, update = true)) return
        try {
            val courses = withTimeoutOrNull(COURSES_WAIT) {
                currentCourses.firstOrNull { it.isNotEmpty() }
            }.orEmpty()
            // Two at a time leave room for what the user opens meanwhile.
            val gate = Semaphore(CONCURRENT_COURSES)
            coroutineScope {
                courses.forEach { course ->
                    launch {
                        gate.withPermit { suspendCatching { files.syncCourseFilesPreview(course.id, orgId) } }
                    }
                }
            }
        } finally {
            _running.value = false
        }
    }

    private suspend fun isNeeded(): Boolean {
        val hidden = preferences.homeWidgets.firstOrNull().orEmpty().any { it.key == WIDGET_FILES && !it.visible }
        return !hidden && files.getRecentFiles(orgId, limit = 1).firstOrNull()?.isEmpty() == true
    }

    private companion object {
        /** An account without courses, or a start without network, ends the wait. */
        val COURSES_WAIT = 1.minutes
        const val CONCURRENT_COURSES = 2
    }
}
