// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import de.studapp2.open.data.persistence.entity.ForumDiscussionEntity
import de.studapp2.open.data.persistence.entity.ForumPostingEntity

/** Cached forum threads and their postings, per institution. */
@Dao
interface ForumDao {
    @Query(
        "SELECT * FROM forum_discussions WHERE orgId = :orgId AND courseId = :courseId " +
            "ORDER BY isSticky DESC, COALESCE(recentActivity, chdate) DESC, id ASC",
    )
    suspend fun discussionsOfCourse(courseId: String, orgId: String): List<ForumDiscussionEntity>

    @Query("SELECT * FROM forum_discussions WHERE id = :id AND orgId = :orgId LIMIT 1")
    suspend fun discussion(id: String, orgId: String): ForumDiscussionEntity?

    @Query("SELECT * FROM forum_discussions WHERE orgId = :orgId ORDER BY courseId ASC, mkdate ASC, id ASC")
    suspend fun allDiscussions(orgId: String): List<ForumDiscussionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiscussions(items: List<ForumDiscussionEntity>)

    @Query(
        "UPDATE forum_discussions SET authorId = :authorId, authorName = :authorName " +
            "WHERE id = :id AND orgId = :orgId",
    )
    suspend fun setAuthor(authorId: String?, authorName: String?, id: String, orgId: String)

    @Query("DELETE FROM forum_discussions WHERE orgId = :orgId AND courseId = :courseId")
    suspend fun deleteDiscussionsOfCourse(courseId: String, orgId: String)

    @Query(
        "SELECT * FROM forum_postings WHERE orgId = :orgId AND discussionId = :discussionId " +
            "ORDER BY mkdate ASC, id ASC",
    )
    suspend fun postingsOfDiscussion(discussionId: String, orgId: String): List<ForumPostingEntity>

    @Query(
        "SELECT discussionId, COUNT(*) AS postings FROM forum_postings " +
            "WHERE orgId = :orgId AND isAnonymous = 0 AND authorId IN (:authorIds) GROUP BY discussionId",
    )
    suspend fun countsBy(authorIds: Set<String>, orgId: String): List<ForumPostingCount>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPostings(items: List<ForumPostingEntity>)

    @Query("DELETE FROM forum_postings WHERE orgId = :orgId AND discussionId = :discussionId")
    suspend fun deletePostingsOfDiscussion(discussionId: String, orgId: String)

    /** Drops the postings whose thread is no longer stored. */
    @Query(
        "DELETE FROM forum_postings WHERE orgId = :orgId " +
            "AND discussionId NOT IN (SELECT id FROM forum_discussions WHERE orgId = :orgId)",
    )
    suspend fun deleteOrphanedPostings(orgId: String)

    /** Replaces the threads of one course; postings of a vanished thread go with it. */
    @Transaction
    suspend fun reconcileDiscussions(courseId: String, orgId: String, fresh: List<ForumDiscussionEntity>) {
        deleteDiscussionsOfCourse(courseId, orgId)
        insertDiscussions(fresh)
        deleteOrphanedPostings(orgId)
    }

    /** Replaces the postings of one thread. */
    @Transaction
    suspend fun reconcilePostings(discussionId: String, orgId: String, fresh: List<ForumPostingEntity>) {
        deletePostingsOfDiscussion(discussionId, orgId)
        insertPostings(fresh)
    }
}

/** How many postings of a thread a query matched. */
data class ForumPostingCount(val discussionId: String, val postings: Int)
