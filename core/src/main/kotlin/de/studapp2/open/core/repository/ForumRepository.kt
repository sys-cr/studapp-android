// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.domain.forum.ForumPosting

/**
 * The forum threads stored on this device, per institution. A complete fetch
 * replaces one course's threads and never touches another's.
 */
interface ForumDiscussionRepository {
    /** The course's threads, in the server's order: pinned first, then by activity. */
    suspend fun ofCourse(courseId: String, orgId: String): List<ForumDiscussion>

    /** One thread, or null when it is not stored. */
    suspend fun find(id: String, orgId: String): ForumDiscussion?

    /** Every stored thread of an institution, for the data export. */
    suspend fun all(orgId: String): List<ForumDiscussion>

    /** Stores a complete fetch; threads that are gone go with their postings. */
    suspend fun reconcile(discussions: List<ForumDiscussion>, courseId: String, orgId: String)

    /** Notes who started a thread, or that nobody may be named. */
    suspend fun setAuthor(authorId: String?, authorName: String?, id: String, orgId: String)

    /** Drops the course's threads and their postings. */
    suspend fun deleteCourse(courseId: String, orgId: String)
}

/** The postings of the threads read on this device, per institution. */
interface ForumPostingRepository {
    /** The postings of a thread, oldest first. */
    suspend fun ofDiscussion(discussionId: String, orgId: String): List<ForumPosting>

    /**
     * How many stored postings [authorIds] wrote under their name, by thread.
     * Anonymous ones do not count.
     */
    suspend fun countsBy(authorIds: Set<String>, orgId: String): Map<String, Int>

    /** Stores a complete fetch of a thread and drops what is gone. */
    suspend fun reconcile(postings: List<ForumPosting>, discussionId: String, orgId: String)

    /** Adds or replaces single postings. */
    suspend fun upsertAll(postings: List<ForumPosting>)

    /** Drops the postings of a thread. */
    suspend fun deleteDiscussion(discussionId: String, orgId: String)
}
