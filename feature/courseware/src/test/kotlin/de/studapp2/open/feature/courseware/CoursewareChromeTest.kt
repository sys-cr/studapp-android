// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import de.studapp2.open.core.domain.courseware.CoursewareBlock
import de.studapp2.open.core.domain.courseware.CoursewareFailure
import de.studapp2.open.core.domain.courseware.CoursewareWebKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoursewareChromeTest {

    @Test
    fun `the error text follows the failure class, as on iOS`() {
        assertEquals(R.string.courseware_error_message, errorMessage(CoursewareFailure.Offline))
        assertEquals(R.string.courseware_error_message, errorMessage(CoursewareFailure.Server))
        assertEquals(R.string.courseware_error_signed_out, errorMessage(CoursewareFailure.Unauthorized))
        assertEquals(R.string.courseware_gone, errorMessage(CoursewareFailure.Forbidden))
        assertEquals(R.string.courseware_gone, errorMessage(CoursewareFailure.NotFound))
        assertEquals(R.string.courseware_error_generic, errorMessage(CoursewareFailure.Rejected))
        assertEquals(R.string.courseware_error_generic, errorMessage(CoursewareFailure.Other))
    }

    @Test
    fun `an embed names its provider before the host, other links only the host`() {
        val embed = link(CoursewareWebKind.Embed, provider = "youtube")
        assertEquals("youtube · www.youtube.com", webLinkSubtitle(embed, "www.youtube.com"))
        assertEquals("www.youtube.com", webLinkSubtitle(embed.copy(provider = ""), "www.youtube.com"))
        assertEquals("www.youtube.com", webLinkSubtitle(embed.copy(provider = null), "www.youtube.com"))
        assertEquals("de.wikipedia.org", webLinkSubtitle(link(CoursewareWebKind.Link, "x"), "de.wikipedia.org"))
    }

    @Test
    fun `a relative time counts whole units of the largest unit that fits`() {
        val inThreeDays = relativeStep(3 * DAY + 5_000)!!
        assertEquals(RelativeUnit.Days, inThreeDays.unit)
        assertEquals(3, inThreeDays.quantity)
        assertTrue(inThreeDays.future)

        val fortyDaysAgo = relativeStep(-40 * DAY)!!
        assertEquals(RelativeUnit.Months, fortyDaysAgo.unit)
        assertEquals(1, fortyDaysAgo.quantity)
        assertFalse(fortyDaysAgo.future)

        assertEquals(RelativeUnit.Weeks, relativeStep(15 * DAY)!!.unit)
        assertEquals(RelativeUnit.Years, relativeStep(400 * DAY)!!.unit)
        assertEquals(RelativeUnit.Minutes, relativeStep(-90_000)!!.unit)
        assertNull(relativeStep(500))
    }

    private fun link(kind: CoursewareWebKind, provider: String?) =
        CoursewareBlock.WebLink("1", "embed", "", kind, "Video", "https://www.youtube.com/watch?v=x", provider)

    private companion object {
        const val DAY = 86_400_000L
    }
}
