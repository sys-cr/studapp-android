// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.domain.blubber.BlubberChatPerson
import de.studapp2.open.core.domain.blubber.BlubberPrivateChatDraft
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.sync.blubber.BlubberConversationService
import de.studapp2.open.data.sync.blubber.BlubberStartResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * A private chat being set up.
 *
 * @property chosen People who will take part.
 * @property candidates People matching the current search.
 * @property message The first message; a chat without one is never created.
 * @property isSending Whether an attempt is running.
 * @property resumable Whether a previous attempt stopped halfway and continues on retry.
 * @property invited Whether the chosen people are invited; the API cannot take anyone out again.
 * @property messageFixed Whether the server may hold the first message already.
 * @property confirmsDiscard Whether the user is being asked about discarding: a chat Stud.IP already has stays there.
 * @property created The finished chat, once it exists and the form is open to lead to it.
 */
data class BlubberNewChatUiState(
    val chosen: List<UserProfile> = emptyList(),
    val candidates: List<UserProfile> = emptyList(),
    val message: String = "",
    val isSending: Boolean = false,
    val resumable: Boolean = false,
    val invited: Boolean = false,
    val messageFixed: Boolean = false,
    val confirmsDiscard: Boolean = false,
    val created: BlubberThread? = null,
) {
    /** Whether the selection is final: an attempt is using it, or the people are invited. */
    val peopleLocked: Boolean get() = isSending || invited

    /** Whether the first message is final: an attempt is using it, or the server may hold it. */
    val messageLocked: Boolean get() = isSending || messageFixed
}

/**
 * Starts a private chat. Creating one is three calls to Stud.IP and there is
 * no way to delete a channel again, so a failed attempt is never started over:
 * the draft remembers what already worked and the retry continues from there,
 * also after the app was closed.
 */
class BlubberNewChatViewModel(
    private val conversationService: BlubberConversationService,
    private val userRepository: UserRepository,
    private val orgId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(BlubberNewChatUiState())

    /** What the sheet shows. */
    val state = _state.asStateFlow()

    private var draft: BlubberPrivateChatDraft? = null
    private var searchJob: Job? = null
    private var isOpen = false

    init {
        viewModelScope.launch { resume() }
    }

    /** The form shows; a chat finished from now on is opened. */
    fun onOpened() {
        isOpen = true
        if (draft != null) viewModelScope.launch { forgetIfRemoved() }
    }

    /** Empties the form when its draft went with the Blubber tile, which this model outlives. */
    private suspend fun forgetIfRemoved() {
        val isRemoved = conversationService.unfinishedChat(orgId) == null
        if (isRemoved && !_state.value.isSending) startAnew()
    }

    private fun startAnew() {
        draft = null
        _state.value = BlubberNewChatUiState()
    }

    /**
     * The form is gone. A running attempt goes on, but its chat is not opened
     * any more: it is in the list, and the next form starts empty.
     */
    fun onClosed() {
        isOpen = false
        if (_state.value.created != null) consumeCreated()
        cancelDiscard()
    }

    /** Shows the chat an earlier attempt left unfinished, unless a new one is already being written. */
    private suspend fun resume() {
        val unfinished = conversationService.unfinishedChat(orgId) ?: return
        if (_state.value != BlubberNewChatUiState()) return
        draft = unfinished
        _state.value = BlubberNewChatUiState(
            chosen = unfinished.participants.map(::profile),
            message = unfinished.message,
        ).continuing(unfinished)
    }

    private fun profile(person: BlubberChatPerson) = UserProfile(
        id = person.id,
        username = "",
        fullName = person.fullName,
        firstName = "",
        lastName = "",
        email = null,
        avatarUrl = null,
        orgId = orgId,
    )

    private fun BlubberNewChatUiState.continuing(draft: BlubberPrivateChatDraft) = copy(
        isSending = false,
        resumable = true,
        invited = draft.invited,
        messageFixed = draft.messageFixed,
    )

    /** Searches people to chat with; below three characters nothing is sent. */
    fun search(term: String) {
        searchJob?.cancel()
        val query = term.trim()
        if (query.length < MIN_SEARCH_LENGTH) {
            _state.value = _state.value.copy(candidates = emptyList())
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MILLIS)
            val found = suspendCatching { userRepository.searchUsers(query, orgId) }.getOrDefault(emptyList())
            _state.value = _state.value.copy(candidates = found)
        }
    }

    /**
     * Adds a person, or takes them back out when already chosen. The hits stay,
     * so several people from one search can be picked in a row. Does nothing
     * once the selection is final.
     */
    fun toggle(user: UserProfile) {
        val current = _state.value
        if (current.peopleLocked) return
        val chosen = if (current.chosen.any { it.id == user.id }) {
            current.chosen.filterNot { it.id == user.id }
        } else {
            current.chosen + user
        }
        _state.value = current.copy(chosen = chosen)
    }

    /** Takes a person back out, unless the selection is final. */
    fun remove(user: UserProfile) {
        if (_state.value.peopleLocked) return
        _state.value = _state.value.copy(chosen = _state.value.chosen.filterNot { it.id == user.id })
    }

    /** Called as the first message is written. */
    fun onMessageChange(text: String) {
        if (_state.value.messageLocked) return
        _state.value = _state.value.copy(message = text)
    }

    /** Whether the chat can be started. */
    fun canStart(): Boolean = with(_state.value) {
        chosen.isNotEmpty() && message.isNotBlank() && !isSending
    }

    /** Runs the attempt, continuing an interrupted one rather than restarting. */
    fun start() {
        if (!canStart()) return
        val current = _state.value
        _state.value = current.copy(isSending = true)
        val participants = current.chosen.map { BlubberChatPerson(it.id, it.fullName) }
        val attempt = draft?.copy(participants = participants, message = current.message)
            ?: BlubberPrivateChatDraft(participants = participants, message = current.message)
        viewModelScope.launch {
            when (val result = conversationService.startPrivateChat(attempt, orgId)) {
                is BlubberStartResult.Created -> {
                    draft = null
                    if (isOpen) {
                        _state.value = _state.value.copy(isSending = false, created = result.thread)
                    } else {
                        consumeCreated()
                    }
                }
                is BlubberStartResult.Incomplete -> {
                    draft = result.draft
                    _state.value = _state.value.continuing(result.draft)
                }
                BlubberStartResult.Removed -> startAnew()
            }
        }
    }

    /** Gives up on an unfinished chat, after asking when Stud.IP may have it already. */
    fun requestDiscard() {
        if (_state.value.isSending) return
        if (_state.value.messageFixed) _state.value = _state.value.copy(confirmsDiscard = true) else discard()
    }

    /** Keeps the unfinished chat after all. */
    fun cancelDiscard() {
        _state.value = _state.value.copy(confirmsDiscard = false)
    }

    /** Gives up on an unfinished chat and starts with an empty form. */
    fun discard() {
        if (_state.value.isSending) return
        searchJob?.cancel()
        startAnew()
        viewModelScope.launch { conversationService.discardUnfinishedChat(orgId) }
    }

    /** The finished chat has been opened or needs no opening: the next one starts with an empty form. */
    fun consumeCreated() {
        searchJob?.cancel()
        _state.value = BlubberNewChatUiState()
    }

    private companion object {
        const val MIN_SEARCH_LENGTH = 3
        const val SEARCH_DEBOUNCE_MILLIS = 300L
    }
}
