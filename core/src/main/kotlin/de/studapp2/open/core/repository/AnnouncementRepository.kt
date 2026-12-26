// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.AnnouncementEditResult
import de.studapp2.open.core.domain.LecturerSendResult
import kotlinx.coroutines.flow.Flow

/** Cached access to Stud.IP announcements plus sync and lecturer write operations. */
interface AnnouncementRepository {
    /** Observes the newest [limit] cached announcements of the organization; see [ListWindow]. */
    fun getAnnouncements(orgId: String, limit: Int): Flow<List<Announcement>>

    /** Every cached announcement, also those past their end date that no list shows (data export). */
    suspend fun allStored(orgId: String): List<Announcement>

    /** Observes one cached announcement, or null when it is not cached. */
    fun getAnnouncement(id: String, orgId: String): Flow<Announcement?>

    /** Observes the newest [limit] unread announcements. */
    fun getUnreadAnnouncements(orgId: String, limit: Int): Flow<List<Announcement>>

    /** Observes the number of unread announcements. */
    fun getUnreadAnnouncementCount(orgId: String): Flow<Int>

    /** Observes the cached announcements of one course. */
    fun getAnnouncementsForCourse(courseId: String, orgId: String): Flow<List<Announcement>>

    /** Fetches the user's announcements from the server into the cache. */
    suspend fun syncAnnouncements(orgId: String)

    /** Refreshes only [courseId]'s news (CourseDetail on-open sync, mirrors iOS). */
    suspend fun syncCourseAnnouncements(courseId: String, orgId: String)

    /** Marks one announcement as read. */
    suspend fun markRead(id: String)

    /**
     * Marks the announcements with [ids] as read in one write, for "mark all as
     * read" on what the list currently shows. Client-side read state only:
     * Stud.IP keeps no read flag for news.
     */
    suspend fun markRead(ids: Collection<String>, orgId: String)

    /**
     * Creates a course announcement (`POST /courses/{id}/news`). Teaching-only,
     * server-enforced. [expiresAtEpochSeconds] sets an optional auto-expiry.
     * Returns a [LecturerSendResult] so the composer can show a specific
     * failure reason (not-a-lecturer / rate-limited / network).
     */
    suspend fun createCourseAnnouncement(
        courseId: String,
        title: String,
        content: String,
        expiresAtEpochSeconds: Long?,
    ): LecturerSendResult

    /**
     * Replaces title, body and visibility end of an existing announcement
     * (`PATCH /news/{id}`) and writes the server's answer into the cache.
     * [content] is plain text, like [createCourseAnnouncement]. A null
     * [expiresAtEpochSeconds] means the default visibility of a new one.
     * Stud.IP decides who may edit; a 404 drops the local copy.
     */
    suspend fun updateAnnouncement(
        id: String,
        orgId: String,
        title: String,
        content: String,
        expiresAtEpochSeconds: Long?,
    ): AnnouncementEditResult

    /**
     * Deletes an announcement (`DELETE /news/{id}`) and removes it from the
     * cache. A 404 also removes the local copy: it is gone either way.
     */
    suspend fun deleteAnnouncement(id: String, orgId: String): AnnouncementEditResult
}
