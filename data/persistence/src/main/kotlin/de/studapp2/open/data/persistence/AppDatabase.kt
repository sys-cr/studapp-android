// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import androidx.room.Database
import androidx.room.RoomDatabase
import de.studapp2.open.data.persistence.dao.AnnouncementDao
import de.studapp2.open.data.persistence.dao.BlubberCommentDao
import de.studapp2.open.data.persistence.dao.BlubberOutboxDao
import de.studapp2.open.data.persistence.dao.BlubberThreadDao
import de.studapp2.open.data.persistence.dao.CourseDao
import de.studapp2.open.data.persistence.dao.EventDao
import de.studapp2.open.data.persistence.dao.FileDao
import de.studapp2.open.data.persistence.dao.ForumDao
import de.studapp2.open.data.persistence.dao.HiddenAuthorDao
import de.studapp2.open.data.persistence.dao.MensaDao
import de.studapp2.open.data.persistence.dao.MessageDao
import de.studapp2.open.data.persistence.dao.OrganizationDao
import de.studapp2.open.data.persistence.dao.ScheduleDao
import de.studapp2.open.data.persistence.dao.SemesterDao
import de.studapp2.open.data.persistence.dao.SyncStampDao
import de.studapp2.open.data.persistence.dao.UserProfileDao
import de.studapp2.open.data.persistence.entity.AnnouncementEntity
import de.studapp2.open.data.persistence.entity.BlubberCommentEntity
import de.studapp2.open.data.persistence.entity.BlubberOutboxEntity
import de.studapp2.open.data.persistence.entity.BlubberThreadEntity
import de.studapp2.open.data.persistence.entity.CourseEntity
import de.studapp2.open.data.persistence.entity.CourseSemesterEntity
import de.studapp2.open.data.persistence.entity.EventEntity
import de.studapp2.open.data.persistence.entity.FileOpenEntity
import de.studapp2.open.data.persistence.entity.FileRefEntity
import de.studapp2.open.data.persistence.entity.FolderEntity
import de.studapp2.open.data.persistence.entity.ForumDiscussionEntity
import de.studapp2.open.data.persistence.entity.ForumPostingEntity
import de.studapp2.open.data.persistence.entity.HiddenAuthorEntity
import de.studapp2.open.data.persistence.entity.MensaCanteenEntity
import de.studapp2.open.data.persistence.entity.MensaDayEntity
import de.studapp2.open.data.persistence.entity.MessageEntity
import de.studapp2.open.data.persistence.entity.OrganizationEntity
import de.studapp2.open.data.persistence.entity.ScheduleSlotEntity
import de.studapp2.open.data.persistence.entity.SemesterEntity
import de.studapp2.open.data.persistence.entity.SyncStampEntity
import de.studapp2.open.data.persistence.entity.UserProfileEntity

/**
 * The local store. The app is signed in to one site at a time and empties the
 * store at sign-out: the ids of most tables are unique within a site only.
 */
@Database(
    entities = [
        CourseEntity::class,
        AnnouncementEntity::class,
        EventEntity::class,
        SemesterEntity::class,
        MessageEntity::class,
        FolderEntity::class,
        FileRefEntity::class,
        FileOpenEntity::class,
        ScheduleSlotEntity::class,
        SyncStampEntity::class,
        BlubberThreadEntity::class,
        BlubberCommentEntity::class,
        BlubberOutboxEntity::class,
        CourseSemesterEntity::class,
        HiddenAuthorEntity::class,
        OrganizationEntity::class,
        MensaDayEntity::class,
        MensaCanteenEntity::class,
        UserProfileEntity::class,
        ForumDiscussionEntity::class,
        ForumPostingEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun courseDao(): CourseDao
    abstract fun announcementDao(): AnnouncementDao
    abstract fun eventDao(): EventDao
    abstract fun semesterDao(): SemesterDao
    abstract fun messageDao(): MessageDao
    abstract fun fileDao(): FileDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun syncStampDao(): SyncStampDao
    abstract fun blubberThreadDao(): BlubberThreadDao
    abstract fun blubberCommentDao(): BlubberCommentDao
    abstract fun blubberOutboxDao(): BlubberOutboxDao
    abstract fun hiddenAuthorDao(): HiddenAuthorDao
    abstract fun organizationDao(): OrganizationDao
    abstract fun mensaDao(): MensaDao
    abstract fun userProfileDao(): UserProfileDao
    abstract fun forumDao(): ForumDao

    companion object {
        /** Current schema version; every bump needs an exported schema in `schemas/`. */
        const val VERSION = 23
    }
}
