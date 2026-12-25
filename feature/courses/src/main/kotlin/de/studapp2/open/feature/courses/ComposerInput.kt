// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

/**
 * Mutable input the composer collects before sending. Started from [draft]
 * when an existing announcement is edited, empty otherwise.
 */
internal class ComposerInput(private val draft: AnnouncementEditDraft?) {
    var title by mutableStateOf(draft?.title.orEmpty())
    var body by mutableStateOf(draft?.body.orEmpty())
    var hasExpiry by mutableStateOf(draft?.hasExpiry == true)

    // Default expiry one week out (mirrors iOS), only used in announcement mode.
    var expiresAtMillis by mutableStateOf(
        draft?.expiresAtMillis ?: (System.currentTimeMillis() + 7L * 24 * 3_600 * 1_000),
    )

    /**
     * Whether leaving would lose something: any text for a new message, any
     * difference from the stored announcement when editing.
     */
    fun hasChanges(): Boolean {
        if (draft == null) return title.isNotBlank() || body.isNotBlank()
        val expiryChanged = hasExpiry != draft.hasExpiry ||
            (hasExpiry && expiresAtMillis != draft.expiresAtMillis)
        return title != draft.title || body != draft.body || expiryChanged
    }

    companion object {
        /** Keeps what was entered across recreation, e.g. a rotation; [draft] stays the point of comparison. */
        fun saver(draft: AnnouncementEditDraft?): Saver<ComposerInput, Any> = listSaver(
            save = { listOf(it.title, it.body, it.hasExpiry, it.expiresAtMillis) },
            restore = { saved ->
                val values = saved.iterator()
                ComposerInput(draft).also {
                    it.title = values.next() as String
                    it.body = values.next() as String
                    it.hasExpiry = values.next() as Boolean
                    it.expiresAtMillis = values.next() as Long
                }
            },
        )
    }
}
