// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.domain.blubber.BlubberCapability
import de.studapp2.open.core.repository.BlubberThreadRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.core.repository.readerId
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.sync.blubber.BlubberSyncService
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppSymbol
import de.studapp2.open.ui.components.StudAppTargetTile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import de.studapp2.open.ui.R as UiR

/**
 * The course's own chat channel, as far as the course detail knows it.
 *
 * @property threadId The channel, or null when this course has none.
 * @property unreadCount Unread messages in it.
 * @property previewText The newest message, if one is stored.
 */
data class BlubberCourseCardState(
    val threadId: String? = null,
    val unreadCount: Int = 0,
    val previewText: String? = null,
)

/**
 * Feeds the chat card in a course detail.
 *
 * The synchronised conversation list is the only source: if it holds a channel
 * for this course, the card appears, otherwise it does not. Asking the server
 * per course is not reliable - it answers wrongly for three of five tools on
 * the demo instance.
 */
internal class BlubberCourseCardViewModel(
    private val syncService: BlubberSyncService,
    private val threadRepository: BlubberThreadRepository,
    private val organizationRepository: OrganizationRepository,
    private val userRepository: UserRepository,
    private val hiddenAuthors: HiddenAuthorRepository,
    private val orgId: String,
    private val courseId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(BlubberCourseCardState())

    /** What the card shows. */
    val state: StateFlow<BlubberCourseCardState> = _state.asStateFlow()

    init {
        refresh()
    }

    /** Re-reads the channel and its unread count from the local store. */
    fun refresh() {
        viewModelScope.launch {
            val organization = suspendCatching { organizationRepository.getOrganizationById(orgId) }.getOrNull()
            if (organization == null || !BlubberCapability.isEnabled(organization)) {
                _state.value = BlubberCourseCardState()
                return@launch
            }
            val thread = suspendCatching { threadRepository.threadForCourse(courseId, orgId) }.getOrNull()
            if (thread == null) {
                _state.value = BlubberCourseCardState()
                return@launch
            }
            val me = suspendCatching { userRepository.readerId(orgId) }.getOrNull().orEmpty()
            // People the user hid on this device count neither as unread nor as preview.
            val hidden = suspendCatching { hiddenAuthors.all(orgId) }.getOrDefault(emptyList())
                .mapTo(mutableSetOf()) { it.authorId }
            _state.value = BlubberCourseCardState(
                threadId = thread.id,
                unreadCount = syncService.unreadCount(thread.id, orgId, me, hidden),
                previewText = syncService.newestVisibleComment(thread.id, orgId, hidden)?.bodyPlain,
            )
        }
    }
}

/**
 * Chat card in a course detail: appears only when the institution offers the
 * chat and the conversation list holds a channel for this course.
 *
 * @param session The signed-in institution.
 * @param courseId The course being shown.
 * @param onOpenChannel Opens the course's channel.
 */
@Composable
internal fun BlubberCourseCard(
    session: SessionState,
    courseId: String,
    onOpenChannel: (String) -> Unit,
) {
    val viewModel: BlubberCourseCardViewModel = koinViewModel(key = "blubber-course-$courseId") {
        parametersOf(session.orgId, session.jsonApiBaseUrl, courseId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(courseId) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val threadId = state.threadId ?: return
    // New posts, or a note that the channel is still empty; a channel with
    // only read messages needs no second line.
    val detail = when {
        state.unreadCount > 0 ->
            pluralStringResource(R.plurals.course_blubber_unread, state.unreadCount, state.unreadCount)
        state.previewText == null -> stringResource(R.string.course_blubber_empty)
        else -> null
    }
    StudAppTargetTile(
        title = stringResource(R.string.course_blubber_title),
        symbol = StudAppIconTileSource.StudApp(StudAppSymbol.Blubber),
        detail = detail,
        marker = state.unreadCount > 0,
        modifier = Modifier.clickable(
            onClickLabel = stringResource(UiR.string.ui_a11y_open),
            role = Role.Button,
        ) { onOpenChannel(threadId) },
    )
}
