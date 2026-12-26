// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.blubber.BlubberChannelSyncState
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberOutboxState
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberOutboxRepository
import de.studapp2.open.core.repository.BlubberThreadRepository
import de.studapp2.open.data.persistence.dao.BlubberCommentDao
import de.studapp2.open.data.persistence.dao.BlubberOutboxDao
import de.studapp2.open.data.persistence.dao.BlubberThreadDao
import de.studapp2.open.data.persistence.entity.BlubberCommentEntity
import de.studapp2.open.data.persistence.entity.BlubberOutboxEntity
import de.studapp2.open.data.persistence.entity.BlubberThreadEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/**
 * JSON used for the two columns that hold a value object rather than a scalar:
 * the per-channel sync state and the delivery state of a queued message.
 * Unknown keys are tolerated so a row written by a newer build still loads.
 */
private val blubberJson = Json { ignoreUnknownKeys = true }

/** Room-backed chat channels of one institution. */
class BlubberThreadRepositoryImpl(private val dao: BlubberThreadDao) : BlubberThreadRepository {
    override fun observeThreads(orgId: String): Flow<List<BlubberThread>> = dao.observeForOrg(orgId).map { rows ->
        rows.map { it.toDomain() }
    }

    override suspend fun upsertAll(threads: List<BlubberThread>) {
        dao.upsertKeepingLocalState(threads.map(BlubberThreadEntity::fromDomain))
    }

    override suspend fun reconcileAll(threads: List<BlubberThread>, orgId: String) {
        dao.reconcile(orgId, threads.map(BlubberThreadEntity::fromDomain))
    }

    override suspend fun find(id: String, orgId: String): BlubberThread? = dao.getById(id, orgId)?.toDomain()

    override suspend fun all(orgId: String): List<BlubberThread> = dao.getForOrg(orgId).map { it.toDomain() }

    override suspend fun threadForCourse(courseId: String, orgId: String): BlubberThread? {
        val stored = dao.getForCourse(courseId, orgId)
        return stored?.toDomain()
    }

    override suspend fun setLocalVisitedAt(visitedAt: Long, id: String, orgId: String) {
        dao.setLocalVisitedAt(visitedAt, id, orgId)
    }

    override suspend fun syncState(id: String, orgId: String): BlubberChannelSyncState? {
        val stored = dao.getById(id, orgId)?.syncStateJson ?: return null
        return runCatching { blubberJson.decodeFromString<BlubberChannelSyncState>(stored) }.getOrNull()
    }

    override suspend fun setSyncState(state: BlubberChannelSyncState, id: String, orgId: String) {
        dao.setSyncState(blubberJson.encodeToString(state), id, orgId)
    }

    override suspend fun delete(id: String, orgId: String) {
        dao.deleteWithMessages(id, orgId)
    }

    override suspend fun deleteAll(orgId: String) {
        dao.deleteAllForOrg(orgId)
    }
}

/** Room-backed messages, read in windows rather than whole channels. */
class BlubberCommentRepositoryImpl(private val dao: BlubberCommentDao) : BlubberCommentRepository {
    override suspend fun upsertAll(comments: List<BlubberComment>) {
        if (comments.isEmpty()) return
        dao.insertAll(comments.map(BlubberCommentEntity::fromDomain))
    }

    override suspend fun delete(ids: Set<String>, orgId: String) {
        if (ids.isEmpty()) return
        dao.deleteByIds(ids.toList(), orgId)
    }

    /** Reads newest-first for the window, then hands it back in timeline order. */
    override suspend fun window(threadId: String, orgId: String, before: Long?, limit: Int): List<BlubberComment> {
        val newestFirst = dao.window(threadId, orgId, before, limit)
        return newestFirst.map { it.toDomain() }.reversed()
    }

    override suspend fun all(threadId: String, orgId: String): List<BlubberComment> {
        val stored = dao.getAllInThread(threadId, orgId)
        return stored.map { it.toDomain() }
    }

    override suspend fun count(threadId: String, orgId: String): Int = dao.countInThread(threadId, orgId)

    override suspend fun deleteAllInThread(threadId: String, orgId: String) {
        dao.deleteAllInThread(threadId, orgId)
    }

    override suspend fun deleteAll(orgId: String) {
        dao.deleteAllForOrg(orgId)
    }
}

/** Room-backed queue of messages waiting to be delivered. */
class BlubberOutboxRepositoryImpl(private val dao: BlubberOutboxDao) : BlubberOutboxRepository {
    override suspend fun save(item: BlubberOutboxItem) {
        dao.insert(item.toEntity())
    }

    override suspend fun update(item: BlubberOutboxItem): Boolean = dao.update(item.toEntity()) > 0

    override suspend fun all(orgId: String): List<BlubberOutboxItem> {
        val stored = dao.getForOrg(orgId)
        return stored.mapNotNull { it.toDomainOrNull() }
    }

    override suspend fun allInThread(threadId: String, orgId: String): List<BlubberOutboxItem> {
        val stored = dao.getForThread(threadId, orgId)
        return stored.mapNotNull { it.toDomainOrNull() }
    }

    override suspend fun remove(id: String, orgId: String) {
        dao.delete(id, orgId)
    }

    override suspend fun deleteAll(orgId: String) {
        dao.deleteAllForOrg(orgId)
    }
}

private fun BlubberOutboxItem.toEntity() = BlubberOutboxEntity(
    id = id,
    orgId = orgId,
    threadId = threadId,
    authorId = authorId,
    content = content,
    createdAt = createdAt,
    attempt = attempt,
    stateJson = blubberJson.encodeToString(state),
    knownCommentIds = knownCommentIds.joinToString(","),
)

/** Null when the stored delivery state cannot be read; such a row is skipped. */
private fun BlubberOutboxEntity.toDomainOrNull(): BlubberOutboxItem? {
    val state = runCatching { blubberJson.decodeFromString<BlubberOutboxState>(stateJson) }.getOrNull()
        ?: return null
    return BlubberOutboxItem(
        id = id,
        orgId = orgId,
        threadId = threadId,
        authorId = authorId,
        content = content,
        createdAt = createdAt,
        attempt = attempt,
        state = state,
        knownCommentIds = knownCommentIds.split(",").filterTo(mutableSetOf()) { it.isNotEmpty() },
    )
}
