// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.blubber.BlubberChannelSyncState
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberPrivateChatDraft
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.domain.blubber.sortedByTimeline
import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberDraftRepository
import de.studapp2.open.core.repository.BlubberOutboxRepository
import de.studapp2.open.core.repository.BlubberThreadRepository
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

internal const val START = 1_750_000_000L
internal const val ORG = "org"
internal const val THREAD = "t1"

internal class FakeThreadRepository : BlubberThreadRepository {
    val threads = mutableMapOf<String, BlubberThread>()
    val states = mutableMapOf<String, BlubberChannelSyncState>()
    var reconciled = 0

    override fun observeThreads(orgId: String): Flow<List<BlubberThread>> = flowOf(threads.values.toList())

    override suspend fun upsertAll(threads: List<BlubberThread>) {
        threads.forEach { this.threads[it.id] = it }
    }

    override suspend fun reconcileAll(threads: List<BlubberThread>, orgId: String) {
        reconciled++
        this.threads.clear()
        threads.forEach { this.threads[it.id] = it }
    }

    override suspend fun find(id: String, orgId: String): BlubberThread? = threads[id]

    override suspend fun all(orgId: String): List<BlubberThread> = threads.values.toList()

    override suspend fun threadForCourse(courseId: String, orgId: String): BlubberThread? = threads.values.firstOrNull {
        it.contextId == courseId
    }

    override suspend fun setLocalVisitedAt(visitedAt: Long, id: String, orgId: String) {
        threads[id]?.let { threads[id] = it.copy(localVisitedAt = visitedAt) }
    }

    override suspend fun syncState(id: String, orgId: String): BlubberChannelSyncState? = states[id]

    override suspend fun setSyncState(state: BlubberChannelSyncState, id: String, orgId: String) {
        states[id] = state
    }

    override suspend fun delete(id: String, orgId: String) {
        threads.remove(id)
        states.remove(id)
    }

    override suspend fun deleteAll(orgId: String) {
        threads.clear()
        states.clear()
    }
}

internal class FakeCommentRepository : BlubberCommentRepository {
    val stored = mutableMapOf<String, BlubberComment>()

    override suspend fun upsertAll(comments: List<BlubberComment>) {
        comments.forEach { stored[it.id] = it }
    }

    override suspend fun delete(ids: Set<String>, orgId: String) {
        ids.forEach { stored.remove(it) }
    }

    override suspend fun window(threadId: String, orgId: String, before: Long?, limit: Int): List<BlubberComment> {
        val visible = all(threadId, orgId).filter { before == null || it.mkdate < before }
        return visible.takeLast(limit)
    }

    override suspend fun all(threadId: String, orgId: String): List<BlubberComment> = stored.values.filter {
        it.threadId == threadId
    }.sortedByTimeline()

    override suspend fun count(threadId: String, orgId: String): Int = all(threadId, orgId).size

    override suspend fun deleteAllInThread(threadId: String, orgId: String) {
        stored.values.filter { it.threadId == threadId }.forEach { stored.remove(it.id) }
    }

    override suspend fun deleteAll(orgId: String) = stored.clear()
}

internal class FakeOutboxRepository : BlubberOutboxRepository {
    val items = mutableMapOf<String, BlubberOutboxItem>()

    override suspend fun save(item: BlubberOutboxItem) {
        items[item.id] = item
    }

    override suspend fun all(orgId: String): List<BlubberOutboxItem> = items.values.sortedBy { it.createdAt }

    override suspend fun allInThread(threadId: String, orgId: String): List<BlubberOutboxItem> = all(orgId).filter {
        it.threadId == threadId
    }

    override suspend fun remove(id: String, orgId: String) {
        items.remove(id)
    }

    override suspend fun deleteAll(orgId: String) = items.clear()
}

/** A `blubber-comments` resource as the server would send it. */
internal fun commentResource(
    id: String,
    mkdate: Long,
    authorId: String = "u-other",
    text: String = "Text",
) = JsonApiResourceObject(
    id = id,
    type = "blubber-comments",
    attributes = buildJsonObject {
        put("content", text)
        put("content-html", "<p>$text</p>")
        put("is-writable", false)
        put("mkdate", mkdate)
        put("chdate", mkdate)
    },
    relationships = buildJsonObject {
        putJsonObject("author") {
            putJsonObject("data") {
                put("id", authorId)
                put("type", "users")
            }
        }
    },
)

/** A `blubber-threads` resource as the server would send it. */
internal fun threadResource(id: String, name: String = "Kanal", latestActivity: Long = START) = JsonApiResourceObject(
    id = id,
    type = "blubber-threads",
    attributes = buildJsonObject {
        put("name", name)
        put("context-type", "private")
        put("is-commentable", true)
        put("latest-activity", latestActivity)
        put("mkdate", START)
        put("chdate", START)
    },
)

internal fun emptyIncluded(): List<JsonApiResourceObject> = emptyList()

internal class FakeDraftRepository : BlubberDraftRepository {
    private val stored = mutableMapOf<String, BlubberPrivateChatDraft>()

    override suspend fun load(orgId: String): BlubberPrivateChatDraft? = stored[orgId]

    override suspend fun save(orgId: String, draft: BlubberPrivateChatDraft?) {
        if (draft == null) stored.remove(orgId) else stored[orgId] = draft
    }

    override suspend fun update(orgId: String, draft: BlubberPrivateChatDraft) {
        if (orgId in stored) stored[orgId] = draft
    }
}
