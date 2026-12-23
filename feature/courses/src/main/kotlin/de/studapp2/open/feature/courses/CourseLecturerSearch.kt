// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Lecturer names for the course search. Stud.IP lists courses without their
 * lecturers and hands them out one course at a time, so they are read only
 * once someone searches, a few at a time, and kept in memory only.
 */
internal class CourseLecturerSearch(
    private val scope: CoroutineScope,
    private val load: suspend (courseId: String) -> List<String>?,
) {
    private val _state = MutableStateFlow(CourseLecturerNames())
    val state: StateFlow<CourseLecturerNames> = _state.asStateFlow()

    private var job: Job? = null

    /**
     * Reads the names still missing for [courseIds] once typing [query] pauses.
     * A newer call replaces a running one; names already read stay, and a
     * course that failed is asked again.
     */
    fun search(query: String, courseIds: List<String>) {
        job?.cancel()
        val missing = courseIds - _state.value.byCourse.keys
        val needed = query.trim().length >= MIN_QUERY_LENGTH && missing.isNotEmpty()
        _state.update { it.copy(isLoading = needed) }
        if (!needed) return
        job = scope.launch {
            delay(TYPING_PAUSE_MILLIS)
            val gate = Semaphore(CONCURRENT_REQUESTS)
            coroutineScope {
                missing.forEach { id ->
                    launch {
                        val names = gate.withPermit { load(id) } ?: return@launch
                        _state.update { it.copy(byCourse = it.byCourse + (id to names)) }
                    }
                }
            }
            _state.update { it.copy(isLoading = false) }
        }
    }

    private companion object {
        const val MIN_QUERY_LENGTH = 3
        const val TYPING_PAUSE_MILLIS = 400L
        const val CONCURRENT_REQUESTS = 3
    }
}

/** Lecturer names read so far, by course id; [isLoading] while more are on their way. */
data class CourseLecturerNames(
    val byCourse: Map<String, List<String>> = emptyMap(),
    val isLoading: Boolean = false,
)
