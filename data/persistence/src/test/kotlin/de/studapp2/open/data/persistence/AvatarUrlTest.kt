// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Which of the avatar sizes Stud.IP offers the app shows. */
class AvatarUrlTest {

    private val noAttributes = JsonObject(emptyMap())

    private fun meta(vararg sizes: String) = buildJsonObject {
        putJsonObject("avatar") { sizes.forEach { put(it, "https://studip.example.org/$it.webp") } }
    }

    @Test
    fun `the medium picture comes first, the normal one carries a border for small uploads`() {
        assertEquals(
            "https://studip.example.org/medium.webp",
            resolveAvatarUrl(noAttributes, meta("small", "medium", "normal")),
        )
    }

    @Test
    fun `without a medium picture the normal and then the small one stand in`() {
        assertEquals("https://studip.example.org/normal.webp", resolveAvatarUrl(noAttributes, meta("small", "normal")))
        assertEquals("https://studip.example.org/small.webp", resolveAvatarUrl(noAttributes, meta("small")))
        assertNull(resolveAvatarUrl(noAttributes, null))
    }
}
