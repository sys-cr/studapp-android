// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.AnnouncementEditError
import de.studapp2.open.core.domain.AnnouncementEditResult
import de.studapp2.open.core.domain.LecturerSendError
import de.studapp2.open.core.domain.LecturerSendResult
import de.studapp2.open.core.domain.forum.ForumMarkup
import de.studapp2.open.core.repository.AnnouncementRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import de.studapp2.open.data.persistence.dao.AnnouncementDao
import de.studapp2.open.data.persistence.entity.AnnouncementEntity
import de.studapp2.open.data.persistence.epochSeconds
import de.studapp2.open.data.persistence.jsonStr
import de.studapp2.open.data.persistence.sync.BranchOutcome
import de.studapp2.open.data.persistence.sync.DeltaSyncRunner
import de.studapp2.open.data.persistence.sync.SyncBatch
import de.studapp2.open.data.persistence.sync.SyncResource
import de.studapp2.open.data.persistence.toAnnouncementEntity
import de.studapp2.open.data.persistence.value
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Instant
import java.time.temporal.ChronoUnit

class AnnouncementRepositoryImpl(
    private val dao: AnnouncementDao,
    private val jsonApiClient: JsonApiClient,
    private val deltaSync: DeltaSyncRunner = DeltaSyncRunner(store = null),
    private val enrolledCourses: EnrolledCourseIdsCache = EnrolledCourseIdsCache(),
) : AnnouncementRepository {

    override fun getAnnouncements(orgId: String, limit: Int): Flow<List<Announcement>> {
        val rows = dao.getAll(orgId, limit, nowSeconds())
        return rows.map { it.map(AnnouncementEntity::toDomain) }
    }

    override suspend fun allStored(orgId: String): List<Announcement> =
        dao.getAllStored(orgId).map(AnnouncementEntity::toDomain)

    override fun getAnnouncement(id: String, orgId: String): Flow<Announcement?> {
        val rows = dao.getById(id, orgId)
        return rows.map { it?.toDomain() }
    }

    override fun getUnreadAnnouncements(orgId: String, limit: Int): Flow<List<Announcement>> {
        val rows = dao.getUnread(orgId, limit, nowSeconds())
        return rows.map { it.map(AnnouncementEntity::toDomain) }
    }

    override fun getUnreadAnnouncementCount(orgId: String): Flow<Int> = dao.getUnreadCount(orgId, nowSeconds())

    override fun getAnnouncementsForCourse(courseId: String, orgId: String): Flow<List<Announcement>> =
        dao.getByCourse(courseId, orgId, nowSeconds())
            .map { it.map(AnnouncementEntity::toDomain) }

    /**
     * Cut-off for the publication window, bound when the flow is created. A
     * news item that expires while its screen stays open disappears on the
     * next subscription, not mid-scroll.
     */
    private fun nowSeconds(): Long = Instant.now().epochSecond

    /**
     * Aggregates announcements from the personal feed, the system-wide
     * start-page feed (`studip/news`) **and** every enrolled course. Most
     * Stud.IP announcements are course-bound (`courses/{id}/news`); the
     * personal `users/{id}/news` feed alone is near-empty on many instances
     * and carries no institution-wide notices, so without the `studip/news`
     * branch the current system-wide announcements never appeared. Per-course
     * pulls run in parallel, capped at [AGGREGATION_CONCURRENCY], and each
     * branch is best-effort: a single 403/empty/absent route must not tank
     * the rest (a server without `studip/news` simply yields nothing).
     *
     * Incremental via [DeltaSyncRunner]; only a complete full fetch deletes.
     */
    override suspend fun syncAnnouncements(orgId: String) {
        // News is scoped to the real user id; "me" 404s on sub-routes.
        val userId = jsonApiClient.currentUserId() ?: return
        deltaSync.run(
            orgId = orgId,
            resource = SyncResource.NEWS,
            fetch = { filter -> fetchAggregated(userId, orgId, filter) },
            apply = { items, reconcile ->
                if (reconcile) dao.reconcile(orgId, items) else dao.upsertPreservingRead(orgId, items)
            },
        )
    }

    private suspend fun fetchAggregated(
        userId: String,
        orgId: String,
        filter: Map<String, String>,
    ): SyncBatch<AnnouncementEntity> {
        val outcome = BranchOutcome()
        // Keyed by id so a news item appearing in both the global feed and a
        // course feed is de-duplicated; the course-scoped copy is inserted last
        // and wins because it carries the courseId for the per-course tab.
        val merged = LinkedHashMap<String, AnnouncementEntity>()
        outcome.pull { pullNews("/users/$userId/news", orgId, filter) }.forEach { merged[it.id] = it }
        // A server that refuses the delta filter refuses it on every news route:
        // this one request answers for all of them instead of one per course.
        if (outcome.deltaRejected) return outcome.batch(emptyList())
        // System-wide announcements shown on the Stud.IP start page to every
        // user, independent of course enrolment.
        outcome.pull { pullNews("/studip/news", orgId, filter) }.forEach { merged[it.id] = it }

        val courseIds = outcome.pull(tolerateAbsence = false) {
            enrolledCourses.get(orgId, userId) { jsonApiClient.enrolledCourseIds(userId) }
        }
        aggregatePerCourse(courseIds) { courseId -> outcome.pull { pullCourseNews(courseId, orgId, filter) } }
            .forEach { merged[it.id] = it }
        return outcome.batch(merged.values.toList())
    }

    override suspend fun syncCourseAnnouncements(courseId: String, orgId: String) {
        val fresh = pullCourseNews(courseId, orgId)
        dao.reconcileCourse(courseId, orgId, fresh)
    }

    private suspend fun pullNews(path: String, orgId: String, filter: Map<String, String>): List<AnnouncementEntity> {
        val out = mutableListOf<AnnouncementEntity>()
        jsonApiClient.paginate(path, extraParams = filter) { res -> res.toAnnouncementEntity(orgId) }
            .collect { out.addAll(it) }
        return out
    }

    /** Per-course `news`; stamps the courseId from the path (the resource omits it). */
    private suspend fun pullCourseNews(
        courseId: String,
        orgId: String,
        filter: Map<String, String> = emptyMap(),
    ): List<AnnouncementEntity> {
        val out = mutableListOf<AnnouncementEntity>()
        jsonApiClient.paginate("/courses/$courseId/news", extraParams = filter) { res ->
            res.toAnnouncementEntity(orgId)
                ?.let { if (it.courseId == null) it.copy(courseId = courseId) else it }
        }.collect { out.addAll(it) }
        return out
    }

    override suspend fun markRead(id: String) = dao.markRead(id)

    override suspend fun markRead(ids: Collection<String>, orgId: String) {
        // Chunked so a long list stays below SQLite's bound-variable limit.
        ids.distinct().chunked(MARK_READ_CHUNK).forEach { dao.markReadBulk(orgId, it) }
    }

    // Result boundary: every failure becomes a typed LecturerSendResult for the UI.
    override suspend fun createCourseAnnouncement(
        courseId: String,
        title: String,
        content: String,
        expiresAtEpochSeconds: Long?,
    ): LecturerSendResult = suspendCatching {
        // Stud.IP 6.2 `AbstractNewsCreate::checkNewsDates` requires BOTH
        // `publication-start` and `publication-end` (with start < end) as
        // ISO-8601 – a missing `publication-start` is the 422 that fails
        // every create. Publish now; end at the chosen expiry, defaulting to
        // now + 30 days when none is set or it is not strictly after start.
        val start = Instant.now().truncatedTo(ChronoUnit.SECONDS)
        val end = publicationEnd(expiresAtEpochSeconds, start)
        val payload = """
            {"data":{"type":"news",
            "attributes":{"title":${jsonApiEscape(title)},"content":${jsonApiEscape(content)},
            "comments-allowed":false,
            "publication-start":"$start","publication-end":"$end"}}}
        """.trimIndent().replace("\n", "")
        val delivered = sends.send(
            text = OutgoingNews(courseId, title, content),
            hasArrived = { since -> isPublished(courseId, title, content, since) },
            post = { jsonApiClient.postJson("/courses/$courseId/news", payload) },
        )
        if (delivered) LecturerSendResult.Sent(null) else LecturerSendResult.Failed(LecturerSendError.Unconfirmed)
    }.getOrElse { LecturerSendResult.Failed(it.toLecturerSendError()) }

    private data class OutgoingNews(val courseId: String, val title: String, val content: String)

    private val sends = UnansweredSends<OutgoingNews>(jsonApiClient::serverTime)

    private suspend fun isPublished(courseId: String, title: String, content: String, since: Long): Boolean {
        val (news, _) = jsonApiClient.fetchPageWithIncluded("/courses/$courseId/news", NEWS_LOOKUP_SIZE)
        return news.any {
            val created = it.attributes?.value("mkdate")?.let(::epochSeconds) ?: 0L
            created >= since &&
                jsonStr(it.attributes?.get("title"))?.trim() == title.trim() &&
                ForumMarkup.saysTheSame(jsonStr(it.attributes?.get("content")).orEmpty(), content)
        }
    }

    override suspend fun updateAnnouncement(
        id: String,
        orgId: String,
        title: String,
        content: String,
        expiresAtEpochSeconds: Long?,
    ): AnnouncementEditResult = editBoundary(id, orgId) {
        // Stud.IP 6.2 `NewsUpdate` validates `publication-start` and
        // `publication-end` on every PATCH, even a sparse one. The start is
        // not cached, so it is read back first and sent unchanged: an
        // announcement scheduled for later must not go out early.
        val current = jsonApiClient.fetchOne("/news/$id") { it.attributes }
        val start = current?.value("publication-start")?.contentOrNull
            ?: return@editBoundary AnnouncementEditResult.Failed(AnnouncementEditError.Network)
        // A kept end date is sent as it is, even one already past: editing the
        // text must not quietly bring an expired announcement back. Stud.IP
        // rejects an end before the start, which surfaces as Rejected.
        val end = expiresAtEpochSeconds?.let(Instant::ofEpochSecond)
            ?: Instant.now().truncatedTo(ChronoUnit.SECONDS).plus(DEFAULT_VISIBILITY_DAYS, ChronoUnit.DAYS)
        val attributes = mapOf(
            "title" to JsonPrimitive(title),
            "content" to JsonPrimitive(content),
            "publication-start" to JsonPrimitive(start),
            "publication-end" to JsonPrimitive(end.toString()),
        )
        val cached = dao.findById(id, orgId)
        val updated = jsonApiClient.patchForResource("/news/$id", "news", id, attributes) {
            it.toAnnouncementEntity(orgId)
        }
        val merged = when {
            updated != null -> updated.copy(
                // The resource carries no course; keep the one the cache knows.
                courseId = updated.courseId ?: cached?.courseId,
                isRead = cached?.isRead ?: true,
            )
            // Accepted without a readable copy: keep the local row in step
            // with what was sent until the next sync brings the server's.
            else -> cached?.copy(title = title, content = content, expire = end.epochSecond)
        }
        merged?.let { dao.insertAll(listOf(it)) }
        AnnouncementEditResult.Done
    }

    override suspend fun deleteAnnouncement(id: String, orgId: String): AnnouncementEditResult =
        editBoundary(id, orgId) {
            jsonApiClient.delete("/news/$id")
            dao.deleteById(id, orgId)
            AnnouncementEditResult.Done
        }

    /**
     * Runs one edit request and turns its failure into a domain error. A 404
     * means the announcement was removed elsewhere, so the stale local copy is
     * dropped here – the caller only has to tell the user.
     */
    // Result boundary: every failure becomes a typed AnnouncementEditResult for the UI.
    private suspend fun editBoundary(
        id: String,
        orgId: String,
        block: suspend () -> AnnouncementEditResult,
    ): AnnouncementEditResult = suspendCatching { block() }.getOrElse { failure ->
        val error = failure.toAnnouncementEditError()
        if (error == AnnouncementEditError.NotFound) dao.deleteById(id, orgId)
        AnnouncementEditResult.Failed(error)
    }
}

/**
 * End of the visibility window: the chosen expiry when it lies after [start],
 * otherwise [start] plus the 30-day default. Stud.IP requires start < end.
 */
private fun publicationEnd(expiresAtEpochSeconds: Long?, start: Instant): Instant = expiresAtEpochSeconds
    ?.let { Instant.ofEpochSecond(it) }
    ?.takeIf { it.isAfter(start) }
    ?: start.plus(DEFAULT_VISIBILITY_DAYS, ChronoUnit.DAYS)

private const val DEFAULT_VISIBILITY_DAYS = 30L

private fun Throwable.toAnnouncementEditError(): AnnouncementEditError = when {
    this !is JsonApiException -> AnnouncementEditError.Network
    httpStatus == HTTP_FORBIDDEN -> AnnouncementEditError.Forbidden
    httpStatus == HTTP_NOT_FOUND -> AnnouncementEditError.NotFound
    httpStatus == HTTP_BAD_REQUEST || httpStatus == HTTP_UNPROCESSABLE -> AnnouncementEditError.Rejected
    else -> AnnouncementEditError.Network
}

private const val HTTP_BAD_REQUEST = 400
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404
private const val HTTP_UNPROCESSABLE = 422

/** Ids per `UPDATE … IN (…)`; well below SQLite's limit of bound variables. */
private const val MARK_READ_CHUNK = 500

/** How many announcements are searched for one whose answer was lost; Stud.IP lists the pinned ones first. */
private const val NEWS_LOOKUP_SIZE = 30
