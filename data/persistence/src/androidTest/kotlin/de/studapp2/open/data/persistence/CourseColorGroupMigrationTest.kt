// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Schema v17 stores a fixed hex colour per course, v18 the colour group. An
 * update must keep each course and turn its colour back into the group it came
 * from, so the course keeps its colour under every scheme.
 */
@RunWith(AndroidJUnit4::class)
class CourseColorGroupMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun storedCourseColoursBecomeTheirColourGroup() {
        helper.createDatabase(DB_NAME, VERSION_WITH_HEX).use { db ->
            insert(db, "c1", "'#6EAD10'", studyGroup = true)
            insert(db, "c2", "'#682c8b'")
            insert(db, "c3", "NULL")
            insert(db, "c4", "'#123456'")
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, AppDatabase.VERSION, true, *ALL_MIGRATIONS)

        val groups = mutableMapOf<String, Int?>()
        val studyGroups = mutableSetOf<String>()
        migrated.query("SELECT id, colorGroup, isStudyGroup FROM courses").use { cursor ->
            while (cursor.moveToNext()) {
                groups[cursor.getString(0)] = if (cursor.isNull(1)) null else cursor.getInt(1)
                if (cursor.getInt(2) == 1) studyGroups += cursor.getString(0)
            }
        }
        migrated.close()
        assertTrue(groups.keys.containsAll(listOf("c1", "c2", "c3", "c4")))
        assertEquals(5, groups["c1"])
        assertEquals(0, groups["c2"])
        assertEquals(null, groups["c3"])
        assertEquals(null, groups["c4"])
        assertEquals(setOf("c1"), studyGroups)
    }

    private fun insert(
        db: androidx.sqlite.db.SupportSQLiteDatabase,
        id: String,
        hex: String,
        studyGroup: Boolean = false,
    ) {
        db.execSQL(
            "INSERT INTO courses (id, number, title, subtitle, description, courseType, location, " +
                "semesterId, orgId, accentColorHex, isStudyGroup) VALUES ('$id', NULL, 'Kurs', NULL, NULL, " +
                "NULL, NULL, 's1', 'org', $hex, ${if (studyGroup) 1 else 0})",
        )
    }

    private companion object {
        const val DB_NAME = "course-colour-migration-test.db"
        const val VERSION_WITH_HEX = 17
    }
}
