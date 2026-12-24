// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import de.studapp2.open.core.domain.Message
import de.studapp2.open.core.domain.UserProfile

/** The recipient search the composer shows: the typed [query], its [state] and the callbacks. */
class RecipientSearchUi(
    val query: String,
    val state: RecipientSearchState,
    val onQueryChange: (String) -> Unit,
    val onAdd: (UserProfile) -> Unit,
)

/** Which composer opens; decides its title (iOS: new, reply, forward). */
enum class ComposeKind { New, Reply, Forward }

/**
 * What a composer opens with. Reply and forward build their subject the iOS
 * way (see [prefixedSubject]); a "contact" entry from elsewhere is a new
 * message with the recipient set.
 */
data class ComposePrefill(
    val kind: ComposeKind = ComposeKind.New,
    val subject: String = "",
    val body: String = "",
    val recipientId: String? = null,
    val recipientName: String? = null,
) {
    companion object {
        /** Reply to [message]: "Re: " subject, the sender as recipient, empty body. */
        fun reply(message: Message): ComposePrefill = ComposePrefill(
            kind = ComposeKind.Reply,
            subject = prefixedSubject(message.subject, "Re: ", REPLY_MARKERS),
            recipientId = message.senderId,
            recipientName = message.senderName,
        )

        /** Forward [message] with its plain-text [body]: "Fwd: " subject, no recipient. */
        fun forward(message: Message, body: String): ComposePrefill = ComposePrefill(
            kind = ComposeKind.Forward,
            subject = prefixedSubject(message.subject, "Fwd: ", FORWARD_MARKERS),
            body = body,
        )

        /** Keeps a prefill across configuration changes and process death. */
        val Saver: Saver<ComposePrefill?, Any> = listSaver<ComposePrefill?, String>(
            save = { prefill ->
                if (prefill == null) {
                    emptyList()
                } else {
                    listOf(
                        prefill.kind.name,
                        prefill.subject,
                        prefill.body,
                        prefill.recipientId.orEmpty(),
                        prefill.recipientName.orEmpty(),
                    )
                }
            },
            restore = { saved ->
                saved.takeIf { it.size == SAVED_FIELDS }?.let {
                    ComposePrefill(
                        kind = ComposeKind.valueOf(it[0]),
                        subject = it[1],
                        body = it[2],
                        recipientId = it[3].ifEmpty { null },
                        recipientName = it[4].ifEmpty { null },
                    )
                }
            },
        )
    }
}

private const val SAVED_FIELDS = 5

/** Reply markers mail clients write; German clients and Stud.IP answer with "AW:". */
private val REPLY_MARKERS = listOf("re:", "aw:")

/** Forward markers, including the German "WG:". */
private val FORWARD_MARKERS = listOf("fwd:", "fw:", "wg:")

/**
 * Puts [prefix] in front of [original] unless it already starts with one of
 * [markers], compared case-insensitively and without the space, so "re:foo",
 * "RE: foo" and "Aw: foo" all count as prefixed. Same rule as iOS.
 */
internal fun prefixedSubject(original: String, prefix: String, markers: List<String>): String {
    val trimmed = original.trim()
    val lowered = trimmed.lowercase()
    return if (markers.any { lowered.startsWith(it) }) trimmed else prefix + trimmed
}

/**
 * The composer's editable state: recipients, subject and body, and what it
 * opened with, so cancel only asks when the user changed something.
 */
@Stable
class ComposeDraft(prefill: ComposePrefill) {
    val kind: ComposeKind = prefill.kind
    var subject by mutableStateOf(prefill.subject)
    var body by mutableStateOf(prefill.body)
    val recipients = mutableStateListOf<UserProfile>().apply {
        val id = prefill.recipientId
        if (!id.isNullOrBlank()) add(stubRecipient(id, prefill.recipientName ?: id))
    }
    private val openedSubject = prefill.subject.trim()
    private val openedBody = prefill.body.trim()

    /** Whether cancelling would throw away text the user wrote (as on iOS). */
    val hasUnsavedText: Boolean
        get() = subject.trim() != openedSubject || body.trim() != openedBody

    /** Subject, body and at least one recipient, and no send running. */
    fun canSend(sending: Boolean): Boolean =
        !sending && recipients.isNotEmpty() && subject.isNotBlank() && body.isNotBlank()

    fun add(user: UserProfile) {
        if (recipients.none { it.id == user.id }) recipients.add(user)
    }

    fun remove(user: UserProfile) {
        recipients.removeAll { it.id == user.id }
    }

    companion object {
        /** Keeps what was written into a composer opened with [prefill] across recreation. */
        fun saver(prefill: ComposePrefill): Saver<ComposeDraft, Any> = listSaver<ComposeDraft, String>(
            save = { draft ->
                listOf(draft.subject, draft.body) + draft.recipients.flatMap { listOf(it.id, it.fullName, it.username) }
            },
            restore = { saved ->
                ComposeDraft(prefill).apply {
                    subject = saved[0]
                    body = saved[1]
                    recipients.clear()
                    saved.drop(2).chunked(RECIPIENT_FIELDS).forEach { (id, name, username) ->
                        recipients.add(stubRecipient(id, name, username))
                    }
                }
            },
        )
    }
}

private const val RECIPIENT_FIELDS = 3

/** A recipient known only by what the composer shows (reply, contact entry, restored draft). */
private fun stubRecipient(id: String, name: String, username: String = "") = UserProfile(
    id = id,
    username = username,
    fullName = name,
    firstName = "",
    lastName = "",
    email = null,
    avatarUrl = null,
    orgId = "",
)
