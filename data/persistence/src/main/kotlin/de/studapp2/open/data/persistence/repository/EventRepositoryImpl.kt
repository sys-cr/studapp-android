// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.repository.EventRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.AppConnectErrors
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import de.studapp2.open.data.jsonapi.UserEventsClient
import de.studapp2.open.data.persistence.dao.CourseDao
import de.studapp2.open.data.persistence.dao.EventDao
import de.studapp2.open.data.persistence.entity.EventEntity
import de.studapp2.open.data.persistence.sync.BranchOutcome
import de.studapp2.open.data.persistence.sync.DeltaSyncRunner
import de.studapp2.open.data.persistence.sync.SyncBatch
import de.studapp2.open.data.persistence.sync.SyncResource
import de.studapp2.open.data.persistence.toEventEntity
import de.studapp2.open.data.persistence.toUserEventEntity
import de.studapp2.open.data.persistence.userEventColorGroup
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

/**
 * Events of one organisation.
 *
 * Where the site's discovery names the app-connect calendar route
 * ([de.studapp2.open.core.domain.Organization.userEventsRoute]), the
 * aggregated sync reads that one route in two-week windows: the person's
 * calendar as the web calendar shows it, with the colour group of each course.
 * That holds only the courses the person shows in the calendar, as on the web.
 * A route that answers 404 (plugin or feature switched off after the discovery
 * was stored), or 401 after the token refresh, sends that run down the core
 * path: `users/{id}/events` plus every enrolled course's `courses/{id}/events`.
 *
 * @param organizations Source of the stored discovery; without it the core path is taken.
 * @param courseDao Receives the courses' colour groups from the calendar route.
 */
class EventRepositoryImpl(
    private val dao: EventDao,
    private val jsonApiClient: JsonApiClient,
    private val deltaSync: DeltaSyncRunner = DeltaSyncRunner(store = null),
    private val enrolledCourses: EnrolledCourseIdsCache = EnrolledCourseIdsCache(),
    private val organizations: OrganizationRepository? = null,
    private val courseDao: CourseDao? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : EventRepository {

    private val userEvents = UserEventsClient(jsonApiClient)

    override fun getEventsInRange(startEpoch: Long, endEpoch: Long, orgId: String): Flow<List<Event>> =
        dao.getInRange(startEpoch, endEpoch, orgId)
            .map { it.map(EventEntity::toDomain) }

    override fun getEventsForCourse(courseId: String, orgId: String): Flow<List<Event>> =
        dao.getByCourse(courseId, orgId)
            .map { it.map(EventEntity::toDomain) }

    /**
     * Reads the calendar route where the site names it. Otherwise, and when the
     * route is not there for this run, aggregates the global `users/{id}/events`
     * feed **and** every enrolled course's `courses/{id}/events`. Lecture dates
     * live in the per-course feeds, so a global-only sync left "Heute"/the
     * timetable near-empty. Per-course pulls run in parallel + capped,
     * best-effort per course (mirrors iOS). Incremental via [DeltaSyncRunner];
     * only a complete full fetch deletes. What arrived is stored even when a
     * part failed; the failure is then thrown.
     */
    override suspend fun syncEvents(orgId: String) {
        val route = userEventsRoute(orgId)
        if (route != null && syncFromCalendarRoute(route, orgId)) return
        // Events are scoped under the real user id; "me" 404s on sub-routes.
        val userId = jsonApiClient.currentUserId() ?: throw IOException("user id not resolved")
        val complete = deltaSync.run(
            orgId = orgId,
            resource = SyncResource.EVENTS,
            fetch = { filter -> fetchAggregated(userId, orgId, filter) },
            apply = { items, reconcile -> if (reconcile) dao.reconcile(orgId, items) else upsert(items) },
        )
        if (!complete) throw IOException("events fetched in part")
    }

    private suspend fun fetchAggregated(
        userId: String,
        orgId: String,
        filter: Map<String, String>,
    ): SyncBatch<EventEntity> {
        val outcome = BranchOutcome()
        // Keyed by id so an event in both the global and a course feed is
        // de-duplicated; the course-scoped copy wins (it carries the courseId).
        val merged = LinkedHashMap<String, EventEntity>()
        outcome.pull {
            val out = mutableListOf<EventEntity>()
            jsonApiClient.paginate("/users/$userId/events", extraParams = filter) { res -> res.toEventEntity(orgId) }
                .collect { out.addAll(it) }
            out
        }.forEach { merged[it.id] = it }

        val courseIds = outcome.pull(tolerateAbsence = false) {
            enrolledCourses.get(orgId, userId) { jsonApiClient.enrolledCourseIds(userId) }
        }
        aggregatePerCourse(courseIds) { courseId -> outcome.pull { pullCourseEvents(courseId, orgId, filter) } }
            .forEach { merged[it.id] = it }
        return outcome.batch(merged.values.toList())
    }

    private suspend fun userEventsRoute(orgId: String): String? =
        organizations?.let { repo -> suspendCatching { repo.getOrganizationById(orgId)?.userEventsRoute }.getOrNull() }

    /**
     * Reads the calendar route and stores what it returned; false when the
     * route is not there for this run, so the caller takes the core path.
     *
     * The window that starts today goes first and alone: if the route is gone,
     * that costs one request. Every window answered: the route gave the whole
     * calendar for the covered span, so the org's other rows go. A window
     * failed: upsert only. The delta stamp of the core path stays untouched –
     * the route has no `updated_since` filter.
     */
    private suspend fun syncFromCalendarRoute(route: String, orgId: String): Boolean {
        val starts = userEventsWindowStarts(clock(), zone())
        val first = starts[USER_EVENTS_PAST_WINDOWS]
        val firstOutcome = pullWindow(route, first)
        if (firstOutcome is WindowOutcome.RouteUnavailable) return false
        val rest = coroutineScope {
            val gate = Semaphore(AGGREGATION_CONCURRENCY)
            starts.filter { it != first }
                .map { start -> async { gate.withPermit { pullWindow(route, start) } } }
                .awaitAll()
        }
        val outcomes = listOf(firstOutcome) + rest
        if (outcomes.any { it is WindowOutcome.RouteUnavailable }) return false

        // Keyed by id: an entry overlapping two windows comes with both.
        val merged = LinkedHashMap<String, EventEntity>()
        val colorGroups = LinkedHashMap<String, Int>()
        for (resource in outcomes.filterIsInstance<WindowOutcome.Entries>().flatMap { it.resources }) {
            resource.toUserEventEntity(orgId)?.let { merged[it.id] = it }
            resource.userEventColorGroup()?.let { (courseId, group) -> colorGroups[courseId] = group }
        }
        if (outcomes.any { it is WindowOutcome.Failed }) {
            upsert(merged.values.toList())
        } else {
            dao.reconcile(orgId, merged.values.toList())
        }
        // Stud.IP's colour first; a colour the person picked in the app stays
        // (the DAO skips those courses). Nothing is written back to Stud.IP.
        if (colorGroups.isNotEmpty()) {
            courseDao?.let { courses -> suspendCatching { courses.setServerColorGroups(orgId, colorGroups) } }
        }
        if (outcomes.any { it is WindowOutcome.Failed }) throw IOException("calendar fetched in part")
        return true
    }

    private sealed interface WindowOutcome {
        data class Entries(val resources: List<JsonApiResourceObject>) : WindowOutcome

        data object Failed : WindowOutcome

        data object RouteUnavailable : WindowOutcome
    }

    private suspend fun pullWindow(route: String, start: Long): WindowOutcome =
        suspendCatching { userEvents.window(route, start) }.fold(
            onSuccess = { WindowOutcome.Entries(it) },
            onFailure = { error ->
                val unavailable = (error as? JsonApiException)?.let(::isCalendarRouteUnavailable) == true
                if (unavailable) WindowOutcome.RouteUnavailable else WindowOutcome.Failed
            },
        )

    private suspend fun upsert(items: List<EventEntity>) {
        if (items.isNotEmpty()) dao.insertAll(items)
    }

    override suspend fun syncCourseEvents(courseId: String, orgId: String) {
        // Upsert (don't reconcile the whole org from a single course's feed).
        val fresh = suspendCatching { pullCourseEvents(courseId, orgId) }.getOrDefault(emptyList())
        upsert(fresh)
    }

    /** Per-course `events`; stamps the courseId from the path (the resource omits it). */
    private suspend fun pullCourseEvents(
        courseId: String,
        orgId: String,
        filter: Map<String, String> = emptyMap(),
    ): List<EventEntity> {
        val out = mutableListOf<EventEntity>()
        jsonApiClient.paginate("/courses/$courseId/events", extraParams = filter) { res ->
            res.toEventEntity(orgId)?.copy(courseId = courseId)
        }.collect { out.addAll(it) }
        return out
    }
}

/**
 * Windows of the calendar route around the start of today. The app shows the
 * calendar in the events list (14 days ahead, 30 back behind "show past"), on
 * the home cover and in the widget (14 days ahead) and in the session
 * reminders (14 days plus the lead time); the course page shows a course's
 * dates from the same table. Three windows back cover the list's past; thirteen
 * ahead reach 26 weeks, a whole semester of course dates as the per-course
 * feeds deliver them, so the course pages keep their dates.
 */
internal const val USER_EVENTS_PAST_WINDOWS = 3
internal const val USER_EVENTS_FUTURE_WINDOWS = 13

/**
 * Step between two window starts: one window less an hour. The server counts
 * its two weeks in its own time zone, so across a daylight-saving change a
 * window can end an hour early; the overlap leaves no gap, and an entry that
 * comes with both windows is kept once by its id.
 */
internal const val USER_EVENTS_WINDOW_STEP_SECONDS = UserEventsClient.WINDOW_SECONDS - 3600

/** Window starts in Unix seconds, ascending, for the instant [nowMillis]. */
internal fun userEventsWindowStarts(nowMillis: Long, zone: ZoneId): List<Long> {
    val today = startOfToday(nowMillis, zone)
    return (-USER_EVENTS_PAST_WINDOWS until USER_EVENTS_FUTURE_WINDOWS)
        .map { today + it * USER_EVENTS_WINDOW_STEP_SECONDS }
}

private fun startOfToday(nowMillis: Long, zone: ZoneId): Long =
    Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().atStartOfDay(zone).toEpochSecond()

/**
 * The calendar route is not there for this run: a 401 that the token refresh
 * did not cure, any 404 (the plugin or the feature switched off after the
 * discovery was stored), or a refusal naming a switched-off app connection.
 */
internal fun isCalendarRouteUnavailable(error: JsonApiException): Boolean =
    error.httpStatus == HTTP_UNAUTHORIZED ||
        error.httpStatus == HTTP_NOT_FOUND ||
        AppConnectErrors.isRouteGone(error.httpStatus, AppConnectErrors.code(error))

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_NOT_FOUND = 404
