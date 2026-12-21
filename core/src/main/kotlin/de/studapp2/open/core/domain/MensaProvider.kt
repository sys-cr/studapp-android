// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import kotlinx.serialization.Serializable

/**
 * Where an institution's mensa data comes from.
 *
 * - [MensaProviderKind.OpenMensa] → structured day card + week view.
 * - [MensaProviderKind.Link] → a "Speiseplan öffnen" Custom-Tab tile.
 * - [MensaProviderKind.None] → no mensa surface at all.
 *
 * The client never scrapes raw HTML; it consumes normalized JSON only.
 */
enum class MensaProviderKind {
    /** Structured menu data from the OpenMensa API. */
    OpenMensa,

    /** A plain link to the institution's web menu. */
    Link,

    /** No mensa data available. */
    None,
    ;

    companion object {
        /** Maps a wire value onto a kind; unknown values degrade to [None]. */
        fun fromWire(raw: String?): MensaProviderKind = when (raw) {
            "openmensa" -> OpenMensa
            "link" -> Link
            else -> None
        }
    }
}

/**
 * Per-institution mensa data-source descriptor on the org record.
 *
 * @property kind Which kind of mensa source the institution uses.
 */
@Serializable
data class MensaProvider(
    val kind: MensaProviderKind,
    /** OpenMensa canteen IDs of this institution's locations. First = favourite. */
    val canteenIds: List<Int> = emptyList(),
    /** Web speise-plan URL; only for [MensaProviderKind.Link]. */
    val url: String? = null,
) {
    /** `true` when this yields a usable structured day card. */
    val hasStructuredFeed: Boolean
        get() = kind == MensaProviderKind.OpenMensa && canteenIds.isNotEmpty()

    /** `true` when any mensa UI should surface at all. */
    val isPresentable: Boolean
        get() = when (kind) {
            MensaProviderKind.OpenMensa -> canteenIds.isNotEmpty()
            MensaProviderKind.Link -> url != null
            MensaProviderKind.None -> false
        }
}

/** Registry id of the mensa feature in the app-connect discovery. */
const val MENSA_FEATURE = "mensa"

/**
 * The mensa source this site presents: only when the registry enables
 * [MENSA_FEATURE] and `links.mensa` yields something presentable. Without the
 * feature there is no tile and no request to OpenMensa, even when the link
 * block is set.
 */
val Organization.enabledMensaProvider: MensaProvider?
    get() = mensaProvider?.takeIf { supportsFeature(MENSA_FEATURE) && it.isPresentable }
