// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.LecturerSendError
import de.studapp2.open.data.jsonapi.JsonApiException

/**
 * Maps a send failure to a domain [LecturerSendError] so the composer can show a
 * specific reason. Keeps [JsonApiException] inside the data layer – the feature
 * layer only ever sees the domain enum. Mirrors the iOS `mapError` mapping
 * (403 → not-a-lecturer, 429 → rate-limited, everything else → network).
 */
internal fun Throwable.toLecturerSendError(): LecturerSendError = when {
    this is JsonApiException && httpStatus == 403 -> LecturerSendError.NotALecturer
    this is JsonApiException && httpStatus == 429 -> LecturerSendError.RateLimited
    else -> LecturerSendError.Network
}
