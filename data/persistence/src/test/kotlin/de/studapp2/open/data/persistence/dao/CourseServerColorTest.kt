// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Room
import de.studapp2.open.data.persistence.AppDatabase
import de.studapp2.open.data.persistence.entity.CourseEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Stud.IP's colour groups from the calendar route on a real SQLite: they
 * replace the stored server colour, never one the person picked in the app.
 */
@RunWith(RobolectricTestRunner::class)
class CourseServerColorTest {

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
    fun theServerColourFillsInAndAChosenOneStays() = runBlocking {
        val dao = db.courseDao()
        dao.insertAll(listOf(course("plain", group = 1), course("none", group = null), course("chosen", group = 2)))
        dao.setChosenColorGroup("chosen", ORG, 7)

        dao.setServerColorGroups(ORG, mapOf("plain" to 4, "none" to 0, "chosen" to 5, "unknown" to 3))

        assertEquals(4, dao.getCourseById("plain", ORG)?.colorGroup)
        assertEquals(0, dao.getCourseById("none", ORG)?.colorGroup)
        assertEquals(7, dao.getCourseById("chosen", ORG)?.colorGroup)
        assertEquals(false, dao.getCourseById("plain", ORG)?.colorChosen)
    }

    @Test
    fun anotherOrganisationIsNotTouched() = runBlocking {
        val dao = db.courseDao()
        dao.insertAll(listOf(course("c1", group = 1)))

        dao.setServerColorGroups("other", mapOf("c1" to 4))

        assertEquals(1, dao.getCourseById("c1", ORG)?.colorGroup)
    }

    private fun course(id: String, group: Int?) = CourseEntity(
        id = id,
        number = null,
        title = id,
        subtitle = null,
        description = null,
        courseType = null,
        location = null,
        semesterId = null,
        orgId = ORG,
        colorGroup = group,
    )

    private companion object {
        const val ORG = "org"
    }
}
