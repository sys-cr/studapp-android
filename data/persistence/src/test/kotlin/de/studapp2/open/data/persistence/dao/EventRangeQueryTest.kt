// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Room
import de.studapp2.open.data.persistence.AppDatabase
import de.studapp2.open.data.persistence.entity.EventEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.random.Random

/**
 * The event range query on a real SQLite: it selected by start
 * only, so a lecture that had begun vanished from the list, the home screen
 * and the widget while it was running.
 */
@RunWith(RobolectricTestRunner::class)
class EventRangeQueryTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun aLectureThatHasStartedIsListed() = runBlocking {
        val at1030 = DAY_START + 10 * HOUR + 30 * MINUTE
        db.eventDao().insertAll(
            listOf(
                event(
                    "running",
                    start = DAY_START + 10 * HOUR + 15 * MINUTE,
                    end = DAY_START + 11 * HOUR + 45 * MINUTE,
                ),
                event("over", start = DAY_START + 8 * HOUR, end = DAY_START + 9 * HOUR),
                event("later", start = DAY_START + 14 * HOUR, end = DAY_START + 15 * HOUR),
                event("other-org", start = DAY_START + 10 * HOUR, end = DAY_START + 12 * HOUR, orgId = "other"),
            ),
        )

        val listed = db.eventDao().getInRange(at1030, at1030 + 14 * DAY, ORG).first()

        assertEquals(listOf("running", "later"), listed.map { it.id })
    }

    /**
     * Property: for random events and windows the query returns exactly the
     * events some second of which lies in the window, ordered by start. Fixed
     * seed; the time domain is small so boundaries (equal start/end/from/until)
     * come up often.
     */
    @Test
    fun theQueryReturnsExactlyTheOverlappingEvents() = runBlocking {
        val random = Random(SEED)
        repeat(ROUNDS) { round ->
            db.eventDao().deleteAllForOrg(ORG)
            val events = List(random.nextInt(0, 12)) { i ->
                val start = random.nextLong(0, 100)
                event("r$round-e$i", start = start, end = start + random.nextLong(0, 40))
            }
            db.eventDao().insertAll(events)
            val from = random.nextLong(0, 120)
            val until = from + random.nextLong(0, 40)

            val listed = db.eventDao().getInRange(from, until, ORG).first()

            val oracle = events.filter { e -> (e.start..e.end).any { it in from..until } }
            val expected = oracle.map { it.id }.toSet()
            assertEquals("round $round window [$from,$until]", expected, listed.map { it.id }.toSet())
            assertEquals(listed.sortedBy { it.start }.map { it.start }, listed.map { it.start })
            // The domain rule the UI uses agrees with the store.
            assertEquals(expected, events.filter { it.toDomain().overlaps(from, until) }.map { it.id }.toSet())
        }
    }

    private fun event(id: String, start: Long, end: Long, orgId: String = ORG) = EventEntity(
        id = id,
        title = id,
        description = null,
        start = start,
        end = end,
        location = null,
        courseId = null,
        eventType = null,
        orgId = orgId,
    )

    private companion object {
        const val ORG = "org"
        const val MINUTE = 60L
        const val HOUR = 3_600L
        const val DAY = 86_400L
        const val DAY_START = 1_779_926_400L
        const val SEED = 20_260_926L
        const val ROUNDS = 200
    }
}
