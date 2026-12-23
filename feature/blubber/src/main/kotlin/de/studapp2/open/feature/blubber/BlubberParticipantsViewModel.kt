// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.sync.blubber.BlubberConversationService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Who takes part in a private chat.
 *
 * @property people Everyone in the chat, by name.
 * @property currentUserId Who is reading, so their own entry is marked.
 * @property failed Whether the last change was refused.
 * @property left Whether the user has left the chat.
 */
data class BlubberParticipantsUiState(
    val people: List<UserProfile> = emptyList(),
    val currentUserId: String = "",
    val failed: Boolean = false,
    val left: Boolean = false,
)

/**
 * Participants of a private chat: who is in it, inviting more people, and
 * leaving. Stud.IP only lets someone remove themselves, so there is no way to
 * throw anyone else out – and the screen says so rather than offering it.
 */
class BlubberParticipantsViewModel(
    private val conversationService: BlubberConversationService,
    private val userRepository: UserRepository,
    private val orgId: String,
    private val threadId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(BlubberParticipantsUiState())

    /** Who takes part. */
    val state = _state.asStateFlow()

    private val _candidates = MutableStateFlow<List<UserProfile>>(emptyList())

    /** People matching the current search, for inviting. */
    val candidates = _candidates.asStateFlow()

    /** Reads the participants. */
    fun load() {
        viewModelScope.launch {
            val me = userRepository.fetchProfile(orgId)?.id.orEmpty()
            val people = suspendCatching { conversationService.participants(threadId, orgId) }
                .getOrDefault(emptyList())
            _state.value = BlubberParticipantsUiState(people = people, currentUserId = me)
        }
    }

    private var searchJob: Job? = null

    /**
     * Searches people to invite; below three characters nothing is sent. Typing
     * is debounced and a newer term cancels the older request, so a slow answer
     * for "Mül" cannot overwrite the one for "Müller".
     */
    fun search(term: String) {
        searchJob?.cancel()
        val query = term.trim()
        if (query.length < MIN_SEARCH_LENGTH) {
            _candidates.value = emptyList()
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MILLIS)
            val found = suspendCatching { userRepository.searchUsers(query, orgId) }.getOrDefault(emptyList())
            // Whoever is in the chat already cannot be invited again.
            val known = _state.value.people.map { it.id }.toSet()
            _candidates.value = found.filterNot { it.id in known }
        }
    }

    /** Invites one more person into the chat. */
    fun invite(user: UserProfile) {
        viewModelScope.launch {
            val added = suspendCatching { conversationService.addParticipants(listOf(user.id), threadId) }
            if (added.isFailure) {
                _state.value = _state.value.copy(failed = true)
                return@launch
            }
            _candidates.value = emptyList()
            load()
        }
    }

    /** The user has seen that the last change was refused. */
    fun acknowledgeFailure() {
        _state.value = _state.value.copy(failed = false)
    }

    /** Leaves the chat and drops it locally. */
    fun leave() {
        viewModelScope.launch {
            val userId = _state.value.currentUserId
            val done = suspendCatching { conversationService.leave(threadId, orgId, userId) }
            _state.value = _state.value.copy(left = done.isSuccess, failed = done.isFailure)
        }
    }

    private companion object {
        const val MIN_SEARCH_LENGTH = 3
        const val SEARCH_DEBOUNCE_MILLIS = 300L
    }
}
