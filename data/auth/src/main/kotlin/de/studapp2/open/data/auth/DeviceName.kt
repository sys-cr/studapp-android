// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.os.Build

/**
 * The name a site lists this device under: the model name (e.g. "Pixel 8"),
 * never the owner's name. Control characters are dropped and the length is
 * capped to what the plugin stores.
 */
internal object DeviceName {
    const val MAX_LENGTH = 64
    private const val FALLBACK = "Android"

    fun current(): String = sanitize(Build.MODEL)

    fun sanitize(model: String?): String = model.orEmpty()
        .map { if (it.isISOControl()) ' ' else it }
        .joinToString("")
        .trim()
        .replace(Regex("\\s+"), " ")
        .take(MAX_LENGTH)
        .trim()
        .ifEmpty { FALLBACK }
}
