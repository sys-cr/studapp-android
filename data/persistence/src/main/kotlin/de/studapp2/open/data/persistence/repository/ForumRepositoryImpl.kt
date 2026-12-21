// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.domain.forum.ForumPosting
import de.studapp2.open.core.domain.forum.ForumReaction
import de.studapp2.open.core.repository.ForumDiscussionRepository
import de.studapp2.open.core.repository.ForumPostingRepository
import de.studapp2.open.data.persistence.dao.ForumDao
import de.studapp2.open.data.persistence.entity.ForumDiscussionEntity
import de.studapp2.open.data.persistence.entity.ForumPostingEntity
import kotlinx.serialization.json.Json

/** Unknown keys are tolerated so a row written by a newer build still loads. */
private val forumJson = Json { ignoreUnknownKeys = true }

/** Room-backed forum threads. */
class ForumDiscussionRepositoryImpl(private val dao: ForumDao) : ForumDiscussionRepository {
    override suspend fun ofCourse(courseId: String, orgId: String): List<ForumDiscussion> =
        dao.discussionsOfCourse(courseId, orgId).map(ForumDiscussionEntity::toDomain)

    override suspend fun find(id: String, orgId: String): ForumDiscussion? = dao.discussion(id, orgId)?.toDomain()

    override suspend fun all(orgId: String): List<ForumDiscussion> =
        dao.allDiscussions(orgId).map(ForumDiscussionEntity::toDomain)

    override suspend fun reconcile(discussions: List<ForumDiscussion>, courseId: String, orgId: String) =
        dao.reconcileDiscussions(courseId, orgId, discussions.map(ForumDiscussionEntity::fromDomain))

    override suspend fun setAuthor(authorId: String?, authorName: String?, id: String, orgId: String) =
        dao.setAuthor(authorId, authorName, id, orgId)

    override suspend fun deleteCourse(courseId: String, orgId: String) =
        dao.reconcileDiscussions(courseId, orgId, emptyList())
}

/** Room-backed forum postings. */
class ForumPostingRepositoryImpl(private val dao: ForumDao) : ForumPostingRepository {
    override suspend fun ofDiscussion(discussionId: String, orgId: String): List<ForumPosting> =
        dao.postingsOfDiscussion(discussionId, orgId).map { it.toDomain() }

    override suspend fun countsBy(authorIds: Set<String>, orgId: String): Map<String, Int> =
        if (authorIds.isEmpty()) {
            emptyMap()
        } else {
            dao.countsBy(authorIds, orgId).associate { it.discussionId to it.postings }
        }

    override suspend fun reconcile(postings: List<ForumPosting>, discussionId: String, orgId: String) =
        dao.reconcilePostings(discussionId, orgId, postings.map { it.toEntity() })

    override suspend fun upsertAll(postings: List<ForumPosting>) = dao.insertPostings(postings.map { it.toEntity() })

    override suspend fun deleteDiscussion(discussionId: String, orgId: String) =
        dao.deletePostingsOfDiscussion(discussionId, orgId)
}

private fun ForumPosting.toEntity() = ForumPostingEntity(
    id = id,
    orgId = orgId,
    discussionId = discussionId,
    parentId = parentId,
    bodyHtml = bodyHtml,
    bodyPlain = bodyPlain,
    isAnonymous = isAnonymous,
    authorId = authorId,
    authorName = authorName,
    reactionsJson = forumJson.encodeToString(reactions),
    mkdate = mkdate,
    chdate = chdate,
)

private fun ForumPostingEntity.toDomain() = ForumPosting(
    id = id,
    orgId = orgId,
    discussionId = discussionId,
    parentId = parentId,
    bodyHtml = bodyHtml,
    bodyPlain = bodyPlain,
    isAnonymous = isAnonymous,
    authorId = authorId,
    authorName = authorName,
    // A posting is worth showing even when its reactions cannot be read.
    reactions = runCatching { forumJson.decodeFromString<List<ForumReaction>>(reactionsJson) }
        .getOrDefault(emptyList()),
    mkdate = mkdate,
    chdate = chdate,
)
