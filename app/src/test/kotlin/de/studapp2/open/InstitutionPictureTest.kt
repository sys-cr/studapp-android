// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.Course
import de.studapp2.open.snapshots.SnapshotFixtures
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Course pictures on the overview load only from the institution's own host. */
class InstitutionPictureTest {

    private val api = "https://studip.example.org/jsonapi.php/v1"

    private fun course(picture: String?): Course = SnapshotFixtures.courses.first().copy(avatarUrl = picture)

    private fun shown(picture: String?): String? =
        HomeUiState(courses = listOf(course(picture))).withInstitutionPictures(api).courses.single().avatarUrl

    @Test
    fun `a picture from the institution stays`() {
        val picture = "https://studip.example.org/pictures/course/c1_medium.png"
        assertEquals(picture, shown(picture))
    }

    @Test
    fun `a picture from elsewhere or without https gives way to the monogram`() {
        assertEquals(null, shown("https://elsewhere.example.net/c1.png"))
        assertEquals(null, shown("http://studip.example.org/pictures/course/c1_medium.png"))
        assertEquals(null, shown(null))
    }
}
