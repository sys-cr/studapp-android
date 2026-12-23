// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit Room migrations. Replacing destructive fallback so a schema bump no
 * longer wipes the user's cached data on update.
 */

/** v5 → v6: adds the server-authority `is-readable` flag to file refs. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE file_refs ADD COLUMN isReadable INTEGER NOT NULL DEFAULT 1")
    }
}

/**
 * v6 → v7: drops the `body` column from `messages` – message bodies are no
 * longer cached (privacy: data minimisation; the body is fetched live on
 * open). SQLite on minSdk 33 predates `ALTER TABLE … DROP COLUMN`, so the
 * table is recreated without the column and the metadata copied over.
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE messages_new (" +
                "id TEXT NOT NULL PRIMARY KEY, orgId TEXT NOT NULL, subject TEXT NOT NULL, " +
                "senderId TEXT, senderName TEXT, isRead INTEGER NOT NULL, mkdate INTEGER NOT NULL)",
        )
        db.execSQL(
            "INSERT INTO messages_new (id, orgId, subject, senderId, senderName, isRead, mkdate) " +
                "SELECT id, orgId, subject, senderId, senderName, isRead, mkdate FROM messages",
        )
        db.execSQL("DROP TABLE messages")
        db.execSQL("ALTER TABLE messages_new RENAME TO messages")
        db.execSQL("CREATE INDEX index_messages_orgId ON messages(orgId)")
        db.execSQL("CREATE INDEX index_messages_mkdate ON messages(mkdate)")
        db.execSQL("CREATE INDEX index_messages_isRead ON messages(isRead)")
    }
}

/**
 * v7 → v8: adds the server-authority folder flags `is-readable` / `is-writable`
 * so locked folders can be disabled and uploads hidden on read-only folders.
 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE folders ADD COLUMN isReadable INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE folders ADD COLUMN isWritable INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * v8 → v9: adds the course reference on schedule slots so course-bound timetable
 * blocks inherit their course colour (instead of hashing the slot id) and a slot
 * tap can resolve to the matching event detail.
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE schedule_slots ADD COLUMN courseId TEXT")
    }
}

/**
 * v9 → v10: adds the event categories column (comma-joined string; Stud.IP 6.2
 * emits categories as an array or a comma-separated string), surfaced as a
 * metadata row on the event detail.
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN categories TEXT")
    }
}

/**
 * v10 → v11: adds the file owner column (for the "uploaded by me" recent-files
 * section) and the client-side file-open stamps table (for the "opened" section).
 */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE file_refs ADD COLUMN ownerId TEXT")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS file_opens " +
                "(fileId TEXT NOT NULL PRIMARY KEY, orgId TEXT NOT NULL, openedAt INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_file_opens_orgId ON file_opens(orgId)")
    }
}

/** v11 → v12: adds the per-organization, per-resource delta-sync stamps. */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sync_stamps` (`orgId` TEXT NOT NULL, `resource` TEXT NOT NULL, " +
                "`lastSuccessAt` INTEGER, `lastFullAt` INTEGER, `deltaRejected` INTEGER NOT NULL, " +
                "PRIMARY KEY(`orgId`, `resource`))",
        )
    }
}

/**
 * v12 → v13: timetable slots are cached per semester (a semester picker chooses
 * which one is shown). The table is recreated with the semester in its key; its
 * rows are server reference data and are fetched again on the next sync.
 */
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS schedule_slots")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `schedule_slots` (`id` TEXT NOT NULL, `orgId` TEXT NOT NULL, " +
                "`semesterId` TEXT NOT NULL, `title` TEXT NOT NULL, `weekday` INTEGER NOT NULL, " +
                "`startMinutes` INTEGER NOT NULL, `endMinutes` INTEGER NOT NULL, `location` TEXT, " +
                "`courseId` TEXT, PRIMARY KEY(`id`, `semesterId`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_schedule_slots_orgId_semesterId` " +
                "ON `schedule_slots` (`orgId`, `semesterId`)",
        )
    }
}

/**
 * v13 → v14: the chat caches channels, a window of their messages and the
 * messages waiting to be sent. The message index is the timeline key, so a
 * channel with a five-digit message count is still read a window at a time.
 */
val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `blubber_threads` (`id` TEXT NOT NULL, `orgId` TEXT NOT NULL, " +
                "`contextType` TEXT NOT NULL, `contextId` TEXT, `name` TEXT NOT NULL, `bodyHtml` TEXT, " +
                "`isCommentable` INTEGER NOT NULL, `isWritable` INTEGER NOT NULL, " +
                "`isFollowed` INTEGER NOT NULL, `latestActivity` INTEGER, `mkdate` INTEGER NOT NULL, " +
                "`chdate` INTEGER NOT NULL, `serverUnseenCount` INTEGER, `localVisitedAt` INTEGER, " +
                "`syncStateJson` TEXT, PRIMARY KEY(`id`, `orgId`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_blubber_threads_orgId_latestActivity` " +
                "ON `blubber_threads` (`orgId`, `latestActivity`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_blubber_threads_orgId_contextType_contextId` " +
                "ON `blubber_threads` (`orgId`, `contextType`, `contextId`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `blubber_comments` (`id` TEXT NOT NULL, `orgId` TEXT NOT NULL, " +
                "`threadId` TEXT NOT NULL, `authorId` TEXT, `authorName` TEXT, `authorAvatarUrl` TEXT, " +
                "`bodyHtml` TEXT NOT NULL, `bodyPlain` TEXT NOT NULL, `contentRaw` TEXT NOT NULL, " +
                "`isWritable` INTEGER NOT NULL, `mkdate` INTEGER NOT NULL, `chdate` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`, `orgId`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_blubber_comments_orgId_threadId_mkdate` " +
                "ON `blubber_comments` (`orgId`, `threadId`, `mkdate`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `blubber_outbox` (`id` TEXT NOT NULL, `orgId` TEXT NOT NULL, " +
                "`threadId` TEXT NOT NULL, `authorId` TEXT NOT NULL, `content` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `attempt` INTEGER NOT NULL, `stateJson` TEXT NOT NULL, " +
                "PRIMARY KEY(`id`, `orgId`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_blubber_outbox_orgId_createdAt` " +
                "ON `blubber_outbox` (`orgId`, `createdAt`)",
        )
    }
}

/**
 * v14 → v15: flags Stud.IP study groups on courses and keeps course ↔ semester
 * membership per semester, so a course listed for several semesters (unlimited
 * courses, study groups) is no longer filed only under the semester synced last.
 * The existing single semester of each course seeds its membership; the study
 * group flag is filled in by the next course sync.
 */
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE courses ADD COLUMN isStudyGroup INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `course_semesters` (`orgId` TEXT NOT NULL, `semesterId` TEXT NOT NULL, " +
                "`courseId` TEXT NOT NULL, PRIMARY KEY(`orgId`, `semesterId`, `courseId`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_course_semesters_courseId` ON `course_semesters` (`courseId`)",
        )
        db.execSQL(
            "INSERT OR IGNORE INTO course_semesters (orgId, semesterId, courseId) " +
                "SELECT orgId, semesterId, id FROM courses WHERE semesterId IS NOT NULL",
        )
    }
}

/**
 * v15 → v16: the outbox remembers which identical comments already existed
 * when a message was queued (so a retry cannot adopt an earlier "ok" as its
 * own), and the people the user hid on this device get their own table.
 */
val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE blubber_outbox ADD COLUMN knownCommentIds TEXT NOT NULL DEFAULT ''")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `hidden_authors` (`orgId` TEXT NOT NULL, `authorId` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `hiddenAt` INTEGER NOT NULL, PRIMARY KEY(`orgId`, `authorId`))",
        )
    }
}

/**
 * v16 → v17: the confirmed site with the snapshot of its last discovery
 * answer, replacing the site list compiled into the app.
 */
val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `organization` (`id` TEXT NOT NULL, `snapshot` TEXT NOT NULL, " +
                "`etag` TEXT, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
    }
}

/**
 * v17 → v18: courses keep the Stud.IP colour group (0–8) instead of a fixed
 * hex colour, so the tone follows the chosen colour scheme, and remember whether
 * the user picked it in the app. Stored hexes are mapped back to their group;
 * SQLite on minSdk 33 cannot drop a column, so the table is rebuilt.
 */
val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `courses_new` (`id` TEXT NOT NULL, `number` TEXT, " +
                "`title` TEXT NOT NULL, `subtitle` TEXT, `description` TEXT, `courseType` TEXT, " +
                "`location` TEXT, `semesterId` TEXT, `orgId` TEXT NOT NULL, `colorGroup` INTEGER, " +
                "`isStudyGroup` INTEGER NOT NULL, `colorChosen` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))",
        )
        val groupOfHex = STUDIP_GROUP_HEXES.withIndex()
            .joinToString(" ") { (group, hex) -> "WHEN '$hex' THEN $group" }
        db.execSQL(
            "INSERT INTO courses_new (id, number, title, subtitle, description, courseType, " +
                "location, semesterId, orgId, colorGroup, isStudyGroup) SELECT id, number, title, " +
                "subtitle, description, courseType, location, semesterId, orgId, " +
                "CASE UPPER(accentColorHex) $groupOfHex ELSE NULL END, isStudyGroup FROM courses",
        )
        db.execSQL("DROP TABLE courses")
        db.execSQL("ALTER TABLE courses_new RENAME TO courses")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_courses_semesterId` ON `courses` (`semesterId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_courses_orgId` ON `courses` (`orgId`)")
    }
}

/**
 * v18 → v19: the canteen plans and names fetched from OpenMensa, kept per
 * site so the mensa tile works offline and asks at most hourly.
 */
val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `mensa_days` (`orgId` TEXT NOT NULL, `canteenId` INTEGER NOT NULL, " +
                "`date` TEXT NOT NULL, `closed` INTEGER NOT NULL, `mealsJson` TEXT NOT NULL, " +
                "`fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`orgId`, `canteenId`, `date`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `mensa_canteens` (`orgId` TEXT NOT NULL, `canteenId` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`orgId`, `canteenId`))",
        )
    }
}

/**
 * v19 → v20: the signed-in person's profile, stored per site so the profile
 * card shows at once and offline.
 */
val MIGRATION_19_20 = object : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `user_profile` (`orgId` TEXT NOT NULL, `id` TEXT NOT NULL, " +
                "`username` TEXT NOT NULL, `fullName` TEXT NOT NULL, `firstName` TEXT NOT NULL, " +
                "`lastName` TEXT NOT NULL, `email` TEXT, `avatarUrl` TEXT, `roles` TEXT NOT NULL, " +
                "PRIMARY KEY(`orgId`))",
        )
    }
}

/**
 * v20 → v21: the forum threads of a course and the postings of the threads
 * that were read, kept per site for reading offline.
 */
val MIGRATION_20_21 = object : Migration(20, 21) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `forum_discussions` (`id` TEXT NOT NULL, `orgId` TEXT NOT NULL, " +
                "`courseId` TEXT NOT NULL, `title` TEXT NOT NULL, `isSticky` INTEGER NOT NULL, " +
                "`isClosed` INTEGER NOT NULL, `authorId` TEXT, `authorName` TEXT, `typeName` TEXT, " +
                "`postingsCount` INTEGER NOT NULL, `unreadCount` INTEGER NOT NULL, `recentActivity` INTEGER, " +
                "`mkdate` INTEGER NOT NULL, `chdate` INTEGER NOT NULL, PRIMARY KEY(`id`, `orgId`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_forum_discussions_orgId_courseId` " +
                "ON `forum_discussions` (`orgId`, `courseId`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `forum_postings` (`id` TEXT NOT NULL, `orgId` TEXT NOT NULL, " +
                "`discussionId` TEXT NOT NULL, `parentId` TEXT, `bodyHtml` TEXT NOT NULL, " +
                "`bodyPlain` TEXT NOT NULL, `isAnonymous` INTEGER NOT NULL, `authorId` TEXT, " +
                "`authorName` TEXT, `reactionsJson` TEXT NOT NULL, `mkdate` INTEGER NOT NULL, " +
                "`chdate` INTEGER NOT NULL, PRIMARY KEY(`id`, `orgId`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_forum_postings_orgId_discussionId_mkdate` " +
                "ON `forum_postings` (`orgId`, `discussionId`, `mkdate`)",
        )
    }
}

/** v21 → v22: the picture a course set in Stud.IP, shown instead of its monogram. */
val MIGRATION_21_22 = object : Migration(21, 22) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `courses` ADD COLUMN `avatarUrl` TEXT")
    }
}

/** v22 → v23: whether the person wrote in a forum thread or subscribed to it. */
val MIGRATION_22_23 = object : Migration(22, 23) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `forum_discussions` ADD COLUMN `isMine` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `forum_discussions` ADD COLUMN `isSubscribed` INTEGER NOT NULL DEFAULT 0")
    }
}

/** The hex colours version 17 stored for the groups 0–8. */
private val STUDIP_GROUP_HEXES = listOf(
    "#682C8B", "#B02E7C", "#D60000", "#F26E00", "#FFBD33",
    "#6EAD10", "#008512", "#0E817B", "#8B6E2C",
)

/** All registered migrations, in order. */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(
    MIGRATION_5_6,
    MIGRATION_6_7,
    MIGRATION_7_8,
    MIGRATION_8_9,
    MIGRATION_9_10,
    MIGRATION_10_11,
    MIGRATION_11_12,
    MIGRATION_12_13,
    MIGRATION_13_14,
    MIGRATION_14_15,
    MIGRATION_15_16,
    MIGRATION_16_17,
    MIGRATION_17_18,
    MIGRATION_18_19,
    MIGRATION_19_20,
    MIGRATION_20_21,
    MIGRATION_21_22,
    MIGRATION_22_23,
)
