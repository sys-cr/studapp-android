// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * The person's own calendar key and, where the site can be subscribed to, the
 * address for the system calendar.
 *
 * Stud.IP serves the feed at `dispatch.php/ical/index/<key>` without a
 * session – the key is the whole authorisation – and its JSON:API has no
 * route that hands the key out. The app-connect plugin adds one
 * (`app-connect/me/ical-key`, feature `icalKey`); without it the manual way
 * remains: open the publish page in the browser and copy the key over.
 *
 * @property key The key, letters and digits.
 * @property subscribeUrl The `webcal://` address for the system calendar, or
 *   `null` when the site is not served the way a calendar app needs it –
 *   https on the default port. The key alone is then all the app can offer.
 */
data class IcalSubscription(
    val key: String,
    val subscribeUrl: String?,
)

/** What asking the site for the person's calendar key came to. */
sealed interface IcalKeyAnswer {
    /** The key, and the address where the site could build one. */
    data class Key(val subscription: IcalSubscription) : IcalKeyAnswer

    /**
     * The site already made as many new keys for the person as it allows for
     * now (`429`); asking again within the hour does not help.
     */
    data object TooManyNewKeys : IcalKeyAnswer

    /**
     * The route is not there any more (`404`): the site switched the app
     * connection or the feature off, or removed the plugin, after the app
     * stored its discovery. The manual way is all that is left.
     */
    data object SwitchedOff : IcalKeyAnswer

    /** No route, no answer, or a body outside the contract. */
    data object Unavailable : IcalKeyAnswer
}
