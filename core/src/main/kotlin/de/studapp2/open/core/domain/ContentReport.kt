// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import java.net.URLEncoder
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * A report of user-generated content (a chat comment, a whole chat, a forum
 * posting, a message) to the institution that runs the Stud.IP, sent as an ordinary mail
 * from the user's own mail app.
 *
 * There is no server of ours in between: the institution moderates its own
 * Stud.IP, and the mail app shows the user exactly what goes out. The mail
 * carries a neutral reference – kind, ids, time – and neither the content nor
 * the author's name: the institution can look the item up itself, and nothing
 * personal is copied into a mailbox just because someone reported it. An
 * institution that publishes no support address gets its reports through the
 * app's own support ([AppAttribution.SUPPORT_EMAIL]); that draft also names the
 * institution, since the support cannot tell it from the ids.
 */
object ContentReport {

    /** What is being reported; the wire value appears in the reference line. */
    enum class Kind(val wireValue: String) {
        BLUBBER_COMMENT("blubber-comment"),
        BLUBBER_THREAD("blubber-thread"),
        FORUM_POSTING("forum-posting"),
        MESSAGE("message"),
    }

    /**
     * The reported item.
     *
     * @property containerId The channel of a chat comment or the discussion of a
     *   forum posting; null for a message.
     * @property createdAt Epoch seconds of the reported item.
     */
    data class Item(val kind: Kind, val itemId: String, val containerId: String?, val createdAt: Long)

    /** The reference block for the mail body. */
    fun reference(item: Item): String = buildString {
        append("type: ").append(item.kind.wireValue).append('\n')
        append("id: ").append(item.itemId).append('\n')
        if (item.containerId != null) {
            val container = if (item.kind == Kind.FORUM_POSTING) "discussion: " else "channel: "
            append(container).append(item.containerId).append('\n')
        }
        append("created: ").append(DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochSecond(item.createdAt)))
    }

    /**
     * Who receives a report.
     *
     * @property siteWithoutAddress Name and host of the institution when the
     *   report goes to the app's support instead of it.
     */
    data class Recipient(val address: String, val siteWithoutAddress: String? = null)

    /**
     * Where a report from [organization] goes: its support address when it is a
     * plain one (see [SupportEmailSanitizer]), otherwise the app's support.
     */
    fun recipient(organization: Organization?): Recipient {
        val address = SupportEmailSanitizer.sanitized(organization?.supportEmail)
        if (address != null) return Recipient(address)
        return Recipient(AppAttribution.SUPPORT_EMAIL, organization?.let { "${it.displayName} (${it.host})" })
    }

    /**
     * The `mailto:` URI, or null when [address] is not a plain address (see
     * [SupportEmailSanitizer]).
     */
    fun mailtoUri(address: String?, subject: String, body: String): String? {
        val recipient = SupportEmailSanitizer.sanitized(address) ?: return null
        return "mailto:$recipient?subject=${encode(subject)}&body=${encode(body)}"
    }

    // RFC 6068 wants percent-encoding; URLEncoder writes form encoding, whose
    // "+" a mail app would show literally.
    private fun encode(text: String): String = URLEncoder.encode(text, Charsets.UTF_8).replace("+", "%20")
}
