// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.widget

import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.data.persistence.entity.EventEntity
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

/** Which appointment the home-screen widget shows, and what it keeps when reading fails. */
class NextEventWidgetTest {

    @Test
    fun `an event that has ended is not shown`() {
        val events = listOf(event("over", start = NOW - 7_200, end = NOW - 1), event("next", start = NOW + 600))

        assertEquals("next", nextWidgetEvent(events, NOW)?.id)
    }

    @Test
    fun `a running event is still the next one`() {
        val events = listOf(event("running", start = NOW - 600, end = NOW + 600), event("later", start = NOW + 3_600))

        assertEquals("running", nextWidgetEvent(events, NOW)?.id)
    }

    @Test
    fun `a cancelled event is skipped and nothing left means nothing shown`() {
        assertNull(nextWidgetEvent(listOf(event("cancelled", start = NOW + 60, cancelled = true)), NOW))
        assertNull(nextWidgetEvent(emptyList(), NOW))
    }

    @Test
    fun `a failed read keeps the state shown last instead of the empty one`() {
        val shown = NextEventWidget.WidgetState("Logik", "Mo., 3. Nov., 10:00")

        assertEquals(shown, NextEventWidget.shownState(shown))
        assertEquals(shown, NextEventWidget.shownState(null))
        // Nothing to show (signed out, no events) is a successful read and replaces it.
        assertEquals(NextEventWidget.WidgetState.EMPTY, NextEventWidget.shownState(NextEventWidget.WidgetState.EMPTY))
        assertEquals(NextEventWidget.WidgetState.EMPTY, NextEventWidget.shownState(null))
    }

    @Test
    fun `a sign-out and a redraw reach a widget that is already drawing`() = runBlocking {
        val redraws = MutableStateFlow(0)
        val session = MutableStateFlow<SessionState?>(mockk { every { orgId } returns "org" })
        val stored = MutableStateFlow(listOf(event("first", start = NOW + 60), event("second", start = NOW + 9_000)))
        var now = NOW
        val seen = mutableListOf<NextEventRead?>()
        val job = launch(Dispatchers.Unconfined) {
            nextEvents(redraws, session, { _, _, _ -> stored }, { now }).collect { seen += it }
        }
        assertEquals("first", seen.last()?.event?.id)

        now = NOW + 8_000
        redraws.value++
        assertEquals("second", seen.last()?.event?.id)

        session.value = null
        assertEquals(NextEventRead(null), seen.last())
        job.cancel()
    }

    @Test
    fun `a failed read is told apart from an empty one and the next redraw reads again`() = runBlocking {
        val redraws = MutableStateFlow(0)
        val session = MutableStateFlow<SessionState?>(mockk { every { orgId } returns "org" })
        var broken = true
        val seen = mutableListOf<NextEventRead?>()
        val job = launch(Dispatchers.Unconfined) {
            nextEvents(redraws, session, { _, _, _ ->
                if (broken) flow { throw IOException("disk") } else flowOf(emptyList())
            }, { NOW }).collect { seen += it }
        }
        assertEquals(listOf<NextEventRead?>(null), seen)

        broken = false
        redraws.value++
        assertEquals(listOf(null, NextEventRead(null)), seen)
        job.cancel()
    }

    private fun event(id: String, start: Long, end: Long = start + 5_400, cancelled: Boolean = false) = EventEntity(
        id = id,
        title = id,
        description = null,
        start = start,
        end = end,
        location = null,
        courseId = null,
        eventType = null,
        orgId = "org",
        isCancelled = cancelled,
    )

    private companion object {
        const val NOW = 1_762_000_000L
    }
}
