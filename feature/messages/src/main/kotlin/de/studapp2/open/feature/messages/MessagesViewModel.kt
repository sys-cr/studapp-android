// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.Message
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.domain.supportsFeature
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.ListWindow
import de.studapp2.open.core.repository.MessageRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

sealed interface MessagesUiState {
    data object Loading : MessagesUiState

    /** [hasOlder] is true when the cache may hold messages beyond the loaded window. */
    data class Loaded(
        val messages: List<Message>,
        val filter: MessageFilter,
        val hasOlder: Boolean = false,
    ) : MessagesUiState

    /** Load failure. Carries no detail: an exception message is not a user-facing text. */
    data object Error : MessagesUiState

    /**
     * The signed-in university does not offer the `messages` JSON:API resource
     * (capability check). The screen shows an unavailable hint instead of an
     * empty inbox. Mirrors the iOS `.unsupported` messages view state.
     */
    data object Unsupported : MessagesUiState
}

/**
 * Filter segments above the message list. "Inbox" = received messages (sender is
 * not the logged-in user); "Sent" = sent by the user; "Unread" = unread inbox
 * messages (sent has no read state for the sender by definition). The split is
 * client-side – there is no server-side box filter.
 */
enum class MessageFilter { Inbox, Sent, Unread }

/**
 * Send lifecycle shared by the reply field and the new-message composer.
 * Success is not a state but a one-shot [MessageSent] event: a `Sent` state
 * would outlive the send in this shared ViewModel, and the composer opened next
 * (e.g. "forward" after a reply) would close at once and lose its content.
 */
enum class SendState { Idle, Sending, Error }

/** Which surface a delivered message came from, so only that surface reacts. */
enum class MessageSent { Reply, NewMessage }

/** Progress of a bulk mark-as-read run. */
data class BulkProgress(val done: Int, val total: Int)

/** Bulk mark-as-read tuning, mirroring iOS. */
private const val BULK_CONCURRENCY = 4

/** At or above this selection size the bulk run shows a progress overlay. */
const val BULK_PROGRESS_THRESHOLD = 10

class MessagesViewModel(
    private val repository: MessageRepository,
    private val userRepository: UserRepository,
    private val organizationRepository: OrganizationRepository,
    private val orgId: String,
    private val hiddenAuthors: HiddenAuthorRepository,
) : ViewModel() {

    // ── Composer recipient search ────────────────────────────────────────────
    private val _composeQuery = MutableStateFlow("")
    val composeQuery: StateFlow<String> = _composeQuery.asStateFlow()
    fun setComposeQuery(q: String) {
        _composeQuery.value = q
    }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val recipientResults: StateFlow<List<UserProfile>> = _composeQuery
        .debounce(300)
        .mapLatest { q ->
            if (q.trim().length < 3) {
                emptyList()
            } else {
                suspendCatching { userRepository.searchUsers(q, orgId) }.getOrDefault(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Active filter segment (Inbox/Sent/Unread). Defaults to Unread – the one
    // segment the user almost always wants on entry (deal with what's still
    // open). refresh() flips this to Inbox once on first load when there is
    // nothing unread, so a clean inbox lands on Eingang instead of an empty
    // Ungelesen list – unless the user has already picked a segment.
    private val _filter = MutableStateFlow(MessageFilter.Unread)
    val filter: StateFlow<MessageFilter> = _filter.asStateFlow()

    // Logged-in user id, resolved on the first successful sync. The filter split
    // (Sent = senderId == me) depends on it; null until a sync has run.
    private val currentUserIdState = MutableStateFlow<String?>(null)

    // True once the user manually taps a segment – locks the smart default so we
    // only ever override the initial guess, never the user's choice.
    private var userPickedFilter = false

    /** Extends the loaded window by one page of older messages. */
    fun loadOlder() {
        window.value += ListWindow.PAGE
    }

    fun setFilter(f: MessageFilter) {
        userPickedFilter = true
        _filter.value = f
    }

    // Capability gate: null = unknown (assume available, like iOS on decode
    // failure), false = the org explicitly lists features but not `messages`.
    private val messagingSupportedState = MutableStateFlow<Boolean?>(null)

    // Rows read from the cache; grows by a page each time older messages are requested.
    private val window = MutableStateFlow(ListWindow.PAGE)

    private val _reportAddress = MutableStateFlow<String?>(null)

    /**
     * Where reports go: the institution's validated support address, else the
     * app's support (see [ContentReport.recipient]); null until resolved.
     */
    val reportAddress: StateFlow<String?> = _reportAddress.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<MessagesUiState> = combine(
        window.flatMapLatest { limit -> repository.getInbox(orgId, limit).map { it to limit } },
        _filter,
        currentUserIdState,
        messagingSupportedState,
        hiddenAuthors.observe(orgId).map { hidden -> hidden.mapTo(mutableSetOf()) { it.authorId } },
    ) { (messages, limit), filter, me, supported, hidden ->
        if (supported == false) {
            MessagesUiState.Unsupported
        } else {
            // People the user hid on this device drop out of every segment.
            val visible = messages.filter { it.senderId == null || it.senderId !in hidden }
            MessagesUiState.Loaded(applyFilter(visible, filter, me), filter, hasOlder = messages.size >= limit)
        }
    }
        .catch { emit(MessagesUiState.Error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MessagesUiState.Loading)

    val unreadCount: StateFlow<Int> = repository
        .getUnreadCount(orgId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            // Capability check first: don't sync the inbox if the org does not
            // offer the `messages` resource. Unknown features (empty set / lookup
            // failure) conservatively pass as available, like iOS.
            if (resolveMessagingSupported() == false) return@launch
            val userId = suspendCatching { repository.syncMessages(orgId) }.getOrNull()
            if (userId != null) currentUserIdState.value = userId
            // Resolve the unread count freshly from the store – the public
            // `unreadCount` flow is `WhileSubscribed` and may not be collected
            // yet when this runs, so reading its `.value` could read a stale 0.
            val unread = suspendCatching { repository.getUnreadCount(orgId).first() }.getOrDefault(0)
            applySmartDefaultFilterIfNeeded(unread)
        }
    }

    /**
     * Resolves whether the org offers the `messages` capability and publishes it.
     * Returns the resolved value. An org with an empty/unknown features set is
     * treated as supporting messaging (conservative, matching iOS).
     */
    private suspend fun resolveMessagingSupported(): Boolean {
        val org = suspendCatching { organizationRepository.getOrganizationById(orgId) }.getOrNull()
        _reportAddress.value = ContentReport.recipient(org?.supportEmail)
        val supported = when {
            org == null -> true // unknown org → don't block
            org.features.isEmpty() -> true // features not populated → don't block
            else -> org.supportsFeature("messages")
        }
        messagingSupportedState.value = supported
        return supported
    }

    /**
     * Splits the merged inbox+outbox list by [filter]. Inbox = received (sender
     * is not me); Sent = own messages; Unread = unread inbox messages. Without a
     * resolved user id, Inbox shows everything defensively and Sent shows nothing.
     */
    private fun applyFilter(
        messages: List<Message>,
        filter: MessageFilter,
        me: String?,
    ): List<Message> = when (filter) {
        MessageFilter.Inbox -> if (me == null) messages else messages.filter { it.senderId != me }
        MessageFilter.Sent -> if (me == null) emptyList() else messages.filter { it.senderId == me }
        MessageFilter.Unread -> messages.filter { !it.isRead && it.senderId != me }
    }

    /**
     * After the first load, flips the default from Unread to Inbox when the inbox
     * carries zero unread messages, so a clean inbox doesn't land on an empty
     * Ungelesen screen. No-op once the user has manually picked a segment.
     */
    private fun applySmartDefaultFilterIfNeeded(unreadInboxCount: Int) {
        if (userPickedFilter || _filter.value != MessageFilter.Unread) return
        if (unreadInboxCount == 0) _filter.value = MessageFilter.Inbox
    }

    fun messageFlow(id: String) = repository.getMessage(id, orgId)

    /** Whether [message] came from someone else, who can be reported or hidden. */
    fun canModerate(message: Message): Boolean =
        !message.senderId.isNullOrBlank() && message.senderId != currentUserIdState.value

    /**
     * Hides everything [message]'s sender writes, on this device only; the
     * settings list the person so the user can undo it.
     */
    fun hideSender(message: Message) {
        val senderId = message.senderId?.takeIf { it.isNotBlank() } ?: return
        if (senderId == currentUserIdState.value) return
        viewModelScope.launch {
            hiddenAuthors.hide(
                HiddenAuthor(
                    orgId = orgId,
                    authorId = senderId,
                    name = message.senderName.orEmpty(),
                    hiddenAt = System.currentTimeMillis() / MILLIS_PER_SECOND,
                ),
            )
        }
    }

    /** Fetches a message's body live (never cached). `null` on failure. */
    suspend fun fetchBody(id: String): String? = repository.fetchMessageBody(id)

    fun markRead(id: String) {
        viewModelScope.launch { suspendCatching { repository.markRead(id, orgId) } }
    }

    fun markAllRead() {
        viewModelScope.launch { suspendCatching { repository.markAllRead(orgId) } }
    }

    // ── Bulk mark-as-read ────────────────────────────────────────────────────
    // Progress of an in-flight bulk run; null when idle. The screen shows a
    // progress overlay once the batch is large enough (see [BULK_PROGRESS_THRESHOLD]).
    private val _bulkProgress = MutableStateFlow<BulkProgress?>(null)
    val bulkProgress: StateFlow<BulkProgress?> = _bulkProgress.asStateFlow()

    /**
     * Marks [ids] read with a bounded concurrency of [BULK_CONCURRENCY] (mirrors
     * iOS) so a large selection neither floods the device request queue nor trips
     * the server rate limit. Surfaces progress for the overlay; individual
     * failures are swallowed (the next sync reconciles).
     */
    fun markSelectedRead(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            _bulkProgress.value = BulkProgress(done = 0, total = ids.size)
            val completed = AtomicInteger(0)
            ids.chunked(BULK_CONCURRENCY).forEach { chunk ->
                chunk.map { id ->
                    async {
                        suspendCatching { repository.markRead(id, orgId) }
                        _bulkProgress.value = BulkProgress(completed.incrementAndGet(), ids.size)
                    }
                }.awaitAll()
            }
            _bulkProgress.value = null
        }
    }

    private val _sendState = MutableStateFlow(SendState.Idle)
    val sendState: StateFlow<SendState> = _sendState.asStateFlow()

    // No replay: only a screen that is open while the send completes hears
    // about it; a screen opened later never sees an old confirmation.
    private val _sent = MutableSharedFlow<MessageSent>(extraBufferCapacity = 1)
    val sent: SharedFlow<MessageSent> = _sent.asSharedFlow()

    /** Sends a reply to [recipientId]. No-op on blank body/missing recipient. */
    fun sendReply(recipientId: String?, subject: String, body: String) {
        if (recipientId.isNullOrBlank() || body.isBlank()) return
        viewModelScope.launch {
            _sendState.value = SendState.Sending
            finishSend(repository.sendMessage(recipientId, subject, body), MessageSent.Reply)
        }
    }

    /** Sends one message to [recipientIds]. No-op on empty recipients/blank body. */
    fun send(recipientIds: List<String>, subject: String, body: String) {
        if (recipientIds.isEmpty() || body.isBlank()) return
        viewModelScope.launch {
            _sendState.value = SendState.Sending
            finishSend(repository.sendMessage(recipientIds, subject, body), MessageSent.NewMessage)
        }
    }

    private fun finishSend(ok: Boolean, kind: MessageSent) {
        _sendState.value = if (ok) SendState.Idle else SendState.Error
        if (ok) {
            _sent.tryEmit(kind)
            refresh()
        }
    }

    fun resetSend() {
        _sendState.value = SendState.Idle
    }
}

private const val MILLIS_PER_SECOND = 1_000L
