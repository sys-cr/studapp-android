// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import java.net.URI
import java.net.URLEncoder

/**
 * Where a course date takes place: the room, its coordinates and a link to the
 * site's own room finder. Stud.IP's core API only carries the free-text room;
 * this comes from the app-connect route for the places of course dates.
 *
 * Build it with [of], which checks the values at the edge.
 *
 * @property name Room name as Stud.IP shows it.
 * @property latitude Latitude in decimal degrees, when the room management knows it.
 * @property longitude Longitude in decimal degrees, when the room management knows it.
 * @property link The site's room finder for this room (https only).
 */
data class EventPlace(
    val name: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val link: String? = null,
) {
    /**
     * A `geo:` link at the room's coordinates, labelled with its name, for the
     * map app the person picks; `null` without coordinates. Only these values
     * leave the app, and only when the person taps.
     */
    val mapsUri: String?
        get() {
            val lat = latitude ?: return null
            val lon = longitude ?: return null
            return "geo:$lat,$lon?q=$lat,$lon(${encodeGeoQuery(name)})"
        }

    companion object {
        private const val MAX_LATITUDE = 90.0
        private const val MAX_LONGITUDE = 180.0

        /**
         * A place, or `null` without a name. Coordinates outside the valid
         * range are dropped as a pair, and so is every link that is not a
         * plain https address.
         */
        fun of(name: String?, latitude: Double?, longitude: Double?, link: String?): EventPlace? {
            val trimmed = name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val inRange = latitude != null &&
                longitude != null &&
                latitude in -MAX_LATITUDE..MAX_LATITUDE &&
                longitude in -MAX_LONGITUDE..MAX_LONGITUDE
            return EventPlace(
                name = trimmed,
                latitude = latitude.takeIf { inRange },
                longitude = longitude.takeIf { inRange },
                link = link?.takeIf(::isHttps),
            )
        }

        /**
         * A `geo:` search for a free-text room the site has no place for, so
         * the map app the person picks can look it up; `null` for blank text.
         * Only the trimmed text leaves the app, and only when the person taps.
         */
        fun mapsSearchUri(freeText: String?): String? {
            val query = freeText?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return "geo:0,0?q=${encodeGeoQuery(query)}"
        }

        /** Percent-encodes [text] for a `geo:` query, with spaces as `%20` rather than `+`. */
        private fun encodeGeoQuery(text: String): String = URLEncoder.encode(text, Charsets.UTF_8).replace("+", "%20")

        private fun isHttps(link: String): Boolean {
            if (link.any { it.isWhitespace() }) return false
            val uri = runCatching { URI(link) }.getOrNull() ?: return false
            return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrEmpty() && uri.rawUserInfo == null
        }
    }
}
