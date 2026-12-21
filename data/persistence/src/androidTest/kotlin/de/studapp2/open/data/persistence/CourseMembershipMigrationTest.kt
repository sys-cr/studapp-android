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
 * Upgrades a database from before the course ↔ semester membership and checks
 * that each cached course keeps its semester (seeded into the membership) and
 * starts out as a regular course until the next sync flags study groups.
 */
@RunWith(AndroidJUnit4::class)
class CourseMembershipMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun upgradingSeedsTheMembershipFromTheCachedSemester() {
        helper.createDatabase(DB_NAME, VERSION_BEFORE_MEMBERSHIP).use { db ->
            db.execSQL(
                "INSERT INTO courses (id, number, title, subtitle, description, courseType, location, " +
                    "semesterId, orgId, accentColorHex) VALUES ('c1', NULL, 'Analysis', NULL, NULL, NULL, NULL, " +
                    "'s1', 'org', NULL)",
            )
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, AppDatabase.VERSION, true, *ALL_MIGRATIONS)

        migrated.query("SELECT semesterId FROM course_semesters WHERE courseId = 'c1' AND orgId = 'org'").use {
            assertTrue(it.moveToFirst())
            assertEquals("s1", it.getString(0))
        }
        migrated.query("SELECT isStudyGroup FROM courses WHERE id = 'c1'").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        migrated.close()
    }

    private companion object {
        const val DB_NAME = "course-membership-migration-test.db"
        const val VERSION_BEFORE_MEMBERSHIP = 14
    }
}
