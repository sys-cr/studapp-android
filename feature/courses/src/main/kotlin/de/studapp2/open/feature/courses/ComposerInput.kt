// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Mutable input the composer collects before sending. Started from [draft]
 * when an existing announcement is edited, empty otherwise.
 */
internal class ComposerInput(private val draft: AnnouncementEditDraft?) {
    var title by mutableStateOf(draft?.title.orEmpty())
    var body by mutableStateOf(draft?.body.orEmpty())
    var hasExpiry by mutableStateOf(draft?.hasExpiry == true)

    // The day as UTC midnight, like the date picker's value. One week out by
    // default (mirrors iOS), only used in announcement mode.
    var expiresAtMillis by mutableStateOf(
        draft?.expiresAtMillis
            ?: LocalDate.now().plusDays(DEFAULT_EXPIRY_DAYS).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )

    /** The last visible day, whatever the time zone of the device. */
    val expiryDay: LocalDate get() = Instant.ofEpochMilli(expiresAtMillis).atOffset(ZoneOffset.UTC).toLocalDate()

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
        private const val DEFAULT_EXPIRY_DAYS = 7L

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
