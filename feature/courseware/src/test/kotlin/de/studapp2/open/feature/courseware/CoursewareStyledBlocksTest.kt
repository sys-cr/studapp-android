// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import de.studapp2.open.core.domain.courseware.AreaOutline
import de.studapp2.open.core.domain.courseware.AreaTarget
import de.studapp2.open.core.domain.courseware.CoursewareText
import de.studapp2.open.core.domain.courseware.CoursewareTimelineItem
import de.studapp2.open.core.domain.courseware.TimelineDateFormat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.Locale

class CoursewareStyledBlocksTest {
    private val original = Locale.getDefault()

    @BeforeEach
    fun germanFormats() = Locale.setDefault(Locale.GERMANY)

    @AfterEach
    fun restore() = Locale.setDefault(original)

    private val item = CoursewareTimelineItem("1969-07-20", "20:17", "Mondlandung", "Apollo 11")

    @Test
    fun `the timeline heading follows the date format`() {
        assertEquals("1969", timelineHeading(item, TimelineDateFormat.Year))
        assertEquals("20.07.1969", timelineHeading(item, TimelineDateFormat.Date))
        assertEquals("20:17", timelineHeading(item, TimelineDateFormat.Time))
        assertEquals("20.07.1969 20:17", timelineHeading(item, TimelineDateFormat.DateTime))
        assertEquals("Mondlandung", timelineHeading(item, TimelineDateFormat.None))
    }

    @Test
    fun `missing parts of a timeline date show as the web shows them`() {
        val undated = item.copy(date = "", time = "")
        assertEquals("", timelineHeading(undated, TimelineDateFormat.Year))
        assertEquals("", timelineHeading(undated, TimelineDateFormat.Date))
        assertEquals("--.--.---- --:--", timelineHeading(undated, TimelineDateFormat.DateTime))
        assertEquals("im Sommer", timelineHeading(item.copy(date = "im Sommer"), TimelineDateFormat.Date))
    }

    @Test
    fun `every courseware icon name has a drawable, unknown ones none`() {
        listOf("learnmodule", "arr_1right", "star", "star-empty", "exclaim-circle", "outer-space", "info").forEach {
            assertNotNull(StudipIcons.of(it), it)
        }
        assertNull(StudipIcons.of("file-spreadsheed"))
        assertNull(StudipIcons.of("../etc"))
    }

    @Test
    fun `named gradients differ, an unknown one is Stud_IP blue`() {
        val blue = CoursewareGradients.brush("color-blue")
        assertEquals(blue, CoursewareGradients.brush("nonsense"))
        listOf("paper", "blue-bar", "faded-sun").forEach { assertNotEquals(blue, CoursewareGradients.brush(it), it) }
    }

    @Test
    fun `loaded pictures replace only their own placeholder`() {
        val rich = CoursewareText.Rich(
            html = """<img src="studapp-file:aaa"><img src="studapp-file:bbb">""",
            images = listOf(CoursewareText.Image("aaa", null, null), CoursewareText.Image("bbb", null, null)),
            truncated = false,
        )
        assertEquals(
            """<img src="data:image/png;base64,AA"><img src="studapp-file:bbb">""",
            CoursewareImageData.filled(rich, mapOf("aaa" to "data:image/png;base64,AA")),
        )
        assertEquals(rich.html, CoursewareImageData.filled(rich, emptyMap()))
    }

    @Test
    fun `chart values print without a needless decimal point`() {
        assertEquals("67", formatValue(67.0))
        assertEquals("-8.8", formatValue(-8.8))
        assertEquals("25.7", formatValue(25.7))
    }

    @Test
    fun `area bounds in canvas space`() {
        assertEquals(listOf(526f, 953f, 100f, 30f), bounds(AreaOutline.Rect(526.0, 953.0, 100.0, 30.0)))
        assertEquals(listOf(5f, 15f, 10f, 10f), bounds(AreaOutline.Circle(10.0, 20.0, 5.0)))
        assertEquals(listOf(-2f, -2f, 6f, 8f), bounds(AreaOutline.Ellipse(1.0, 2.0, 3.0, 4.0)))
    }

    @Test
    fun `an area opens its address, a page in the tree, or nothing`() {
        val opened = mutableListOf<String>()
        val handlers = BlockHandlers(
            instanceHosts = emptySet(),
            images = null,
            openExternal = { opened += "web:$it" },
            openBlubber = null,
            openWeb = {},
            openPage = { opened += "page:$it" },
            openFile = { _, _ -> },
        )
        areaAction(AreaTarget.External("https://a.example"), handlers)?.invoke()
        assertNull(areaAction(AreaTarget.Page("12"), handlers), "no tree, no page")
        assertNull(areaAction(AreaTarget.None, handlers))
        assertEquals(listOf("web:https://a.example"), opened)
    }
}
