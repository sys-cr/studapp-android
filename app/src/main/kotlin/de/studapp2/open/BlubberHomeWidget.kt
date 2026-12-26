// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.domain.blubber.BlubberCapability
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.core.repository.readerId
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.sync.blubber.BlubberSyncService
import de.studapp2.open.ui.components.SectionHeadingGap
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppSectionHeading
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
 * What the home tile knows about the chat.
 *
 * @property available Whether the institution offers the chat at all.
 * @property hasUnread Whether any stored channel holds unread messages.
 */
data class BlubberHomeState(
    val available: Boolean = false,
    val hasUnread: Boolean = false,
)

/**
 * Feeds the chat tile on the home screen.
 *
 * The tile shows a marker rather than a number, and the marker comes from what
 * the chat already stored locally. That way the home screen never triggers a
 * request of its own – the app deliberately does not poll in the background.
 */
internal class BlubberHomeViewModel(
    private val syncService: BlubberSyncService,
    private val organizationRepository: OrganizationRepository,
    private val userRepository: UserRepository,
    private val hiddenAuthors: HiddenAuthorRepository,
    private val orgId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(BlubberHomeState())

    /** What the tile shows. */
    val state: StateFlow<BlubberHomeState> = _state.asStateFlow()

    init {
        refresh()
    }

    /** Re-reads the capability and the local unread marker. */
    fun refresh() {
        viewModelScope.launch {
            val organization = suspendCatching { organizationRepository.getOrganizationById(orgId) }.getOrNull()
            val available = organization != null && BlubberCapability.isEnabled(organization)
            if (!available) {
                _state.value = BlubberHomeState(available = false)
                return@launch
            }
            val me = suspendCatching { userRepository.readerId(orgId) }.getOrNull().orEmpty()
            val hidden = suspendCatching { hiddenAuthors.all(orgId) }.getOrDefault(emptyList())
                .mapTo(mutableSetOf()) { it.authorId }
            _state.value = BlubberHomeState(
                available = true,
                hasUnread = syncService.hasUnread(orgId, me, hidden),
            )
        }
    }
}

/**
 * The chat tile: opens the chats, and says that something new is waiting
 * without naming a number – counting would mean asking the server.
 *
 * @param state What the tile knows.
 * @param onOpen Opens the chats.
 */
@Composable
internal fun BlubberHomeWidget(state: BlubberHomeState, onOpen: () -> Unit) {
    if (!state.available) return
    // Headed like every other home block; the whole block opens the chats.
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(UiR.string.ui_a11y_open), role = Role.Button, onClick = onOpen)
            .testTag("home.widget.blubber"),
        verticalArrangement = Arrangement.spacedBy(SectionHeadingGap),
    ) {
        StudAppSectionHeading(stringResource(R.string.home_blubber_heading), showsChevron = true)
        StudAppTargetTile(
            title = stringResource(R.string.home_blubber),
            symbol = StudAppIconTileSource.StudApp(StudAppSymbol.Blubber),
            detail = stringResource(if (state.hasUnread) R.string.home_blubber_unread else R.string.home_blubber_empty),
            marker = state.hasUnread,
        )
    }
}

/**
 * The chat tile with its own screen model, so the home screen keeps its
 * aggregate free of a surface that may not exist at this institution at all.
 *
 * @param session The signed-in institution.
 * @param onOpen Opens the chats.
 */
@Composable
internal fun BlubberHomeSlot(session: SessionState, onOpen: () -> Unit) {
    val viewModel: BlubberHomeViewModel = koinViewModel {
        parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(session.orgId) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    BlubberHomeWidget(state = state, onOpen = onOpen)
}
