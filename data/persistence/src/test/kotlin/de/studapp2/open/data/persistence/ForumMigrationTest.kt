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
 * Upgrading from version 20, built from its exported schema: the stored rows
 * stay, and Room accepts the forum tables the migration creates (it compares
 * every table with the entities when it opens the file).
 */
@RunWith(RobolectricTestRunner::class)
class ForumMigrationTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun upgradingKeepsTheRowsAndAddsTheForumTables() {
        createVersion20().use { old ->
            old.execSQL("INSERT INTO organization (id, snapshot, etag, fetchedAt) VALUES ('$ORG', '{}', NULL, 1)")
            old.execSQL("INSERT INTO hidden_authors (orgId, authorId, name, hiddenAt) VALUES ('$ORG', 'u1', 'Kim', 1)")
        }

        val room = Room.databaseBuilder(context, AppDatabase::class.java, DB_NAME)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        val migrated = room.openHelper.writableDatabase

        fun count(table: String) = migrated.query("SELECT COUNT(*) FROM $table").use {
            assertTrue(it.moveToFirst())
            it.getInt(0)
        }
        assertEquals(AppDatabase.VERSION, migrated.version)
        assertEquals(1, count("organization"))
        assertEquals(1, count("hidden_authors"))
        assertEquals(0, count("forum_discussions"))
        assertEquals(0, count("forum_postings"))
        room.close()
    }

    private fun createVersion20(): SQLiteDatabase {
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
        const val DB_NAME = "forum-migration-test.db"
        const val ORG = "studip.example.org"
        const val OLD_VERSION = 20
        const val SCHEMA = "schemas/de.studapp2.open.data.persistence.AppDatabase/$OLD_VERSION.json"
        const val TABLE_PLACEHOLDER = "\${TABLE_NAME}"
    }
}
