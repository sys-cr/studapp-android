// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import java.net.URI
import kotlin.math.ceil

/**
 * Which pictures a chat may load. Only https URLs on the institution's own
 * Stud.IP host are fetched: an image from anywhere else would tell a third
 * party that – and when – someone read the message.
 */
object BlubberMediaPolicy {
    /** Most images shown per message; further ones stay in the text as links. */
    const val MAX_IMAGES_PER_MESSAGE = 4

    /** Whether [url] may be fetched for an institution served from [allowedHost]. */
    fun isLoadable(url: String, allowedHost: String): Boolean {
        if (allowedHost.isBlank()) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() != "https") return false
        if (uri.userInfo != null) return false
        val host = uri.host?.lowercase() ?: return false
        return host == allowedHost.lowercase()
    }

    /**
     * Source of every image in a message body, in order, at most
     * [MAX_IMAGES_PER_MESSAGE]; the ampersand entity in the attribute is
     * decoded so the URL matches what the server serves.
     */
    fun imageSources(html: String): List<String> {
        val urls = LinkedHashSet<String>()
        for (match in IMG_SRC.findAll(html)) {
            urls += match.groupValues[1].replace("&amp;", "&")
            if (urls.size == MAX_IMAGES_PER_MESSAGE) break
        }
        return urls.toList()
    }

    /** Longest edge in pixels an image is decoded to for [dp] at [density]. */
    fun targetPixelSize(dp: Double, density: Double): Int = maxOf(1, ceil(dp * density).toInt())

    // Tag and value both stop at `<`/`>`: unbounded `[^>]*` and `[^"]+` let every
    // never-closed `<img` rescan the rest of the body – quadratic in its length.
    private val IMG_SRC = Regex("""<img\b[^<>]*\bsrc\s*=\s*"([^"<>]+)"""", RegexOption.IGNORE_CASE)
}
