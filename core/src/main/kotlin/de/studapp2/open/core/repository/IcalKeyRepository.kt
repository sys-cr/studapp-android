// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.IcalKeyAnswer

/** The calendar key of the signed-in person, where the site hands it out. */
interface IcalKeyRepository {
    /**
     * Whether the site's discovery names the key route, so the subscription is
     * one action instead of three steps.
     */
    suspend fun isAvailable(): Boolean

    /**
     * The person's key, created by the site on the first ask; see
     * [IcalKeyAnswer] for what else can come back.
     *
     * Asked when the person wants the subscription, never on opening a screen:
     * the call creates a key where none exists, and that is a standing read
     * access to the calendar nobody should get by just looking.
     */
    suspend fun subscription(): IcalKeyAnswer

    /**
     * Drops the key, which stops every subscription built on it; `false` when
     * that did not work. The next [subscription] makes a new one.
     */
    suspend fun reset(): Boolean
}
