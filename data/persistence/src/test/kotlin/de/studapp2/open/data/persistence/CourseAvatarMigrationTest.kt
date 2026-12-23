// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/**
 * Upgrading from version 21, built from its exported schema: the cached courses
 * stay and get an empty picture column, which Room accepts on opening.
 */
@RunWith(RobolectricTestRunner::class)
class CourseAvatarMigrationTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun upgradingKeepsTheCoursesAndAddsTheirPicture() {
        createVersion21().use { old ->
            old.execSQL(
                "INSERT INTO courses (id, number, title, subtitle, description, courseType, location, " +
                    "semesterId, orgId, colorGroup, isStudyGroup, colorChosen) " +
                    "VALUES ('c1', NULL, 'Analysis', NULL, NULL, NULL, NULL, 's1', '$ORG', 2, 0, 0)",
            )
        }

        val room = Room.databaseBuilder(context, AppDatabase::class.java, DB_NAME)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        val migrated = room.openHelper.writableDatabase

        assertEquals(AppDatabase.VERSION, migrated.version)
        migrated.query("SELECT title, colorGroup, avatarUrl FROM courses WHERE id = 'c1'").use {
            assertTrue(it.moveToFirst())
            assertEquals("Analysis", it.getString(0))
            assertEquals(2, it.getInt(1))
            assertTrue(it.isNull(2))
        }
        room.close()
    }

    private fun createVersion21(): SQLiteDatabase {
        val schema = Json.parseToJsonElement(File(SCHEMA).readText()).jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath(DB_NAME).apply { parentFile?.mkdirs() }
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        schema.getValue("entities").jsonArray.map { it.jsonObject }.forEach { entity ->
            val table = entity.text("tableName")
            val indices = (entity["indices"] as? JsonArray).orEmpty().map { it.jsonObject }
            (listOf(entity) + indices).forEach { db.execSQL(it.text("createSql").replace(TABLE_PLACEHOLDER, table)) }
        }
        schema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
        db.version = OLD_VERSION
        return db
    }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private companion object {
        const val DB_NAME = "course-avatar-migration-test.db"
        const val ORG = "studip.example.org"
        const val OLD_VERSION = 21
        const val SCHEMA = "schemas/de.studapp2.open.data.persistence.AppDatabase/$OLD_VERSION.json"
        const val TABLE_PLACEHOLDER = "\${TABLE_NAME}"
    }
}
