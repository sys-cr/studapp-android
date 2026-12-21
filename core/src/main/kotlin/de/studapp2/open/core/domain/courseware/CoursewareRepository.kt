// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import kotlinx.coroutines.CancellationException

/** What a Courseware read brought. */
sealed interface CoursewareResult<out T> {
    /** A current answer. */
    data class Fresh<T>(val value: T) : CoursewareResult<T>

    /** What this session loaded before; the instance could not be asked ([failure]). */
    data class Stale<T>(val value: T, val failure: CoursewareFailure) : CoursewareResult<T>

    /** Nothing to show. */
    data class Failed(val failure: CoursewareFailure) : CoursewareResult<Nothing>
}

/** The value of a result that has one. */
val <T> CoursewareResult<T>.valueOrNull: T?
    get() = when (this) {
        is CoursewareResult.Fresh -> value
        is CoursewareResult.Stale -> value
        is CoursewareResult.Failed -> null
    }

/**
 * What the session keeps of Courseware: in memory only, per site, gone with
 * the session ([clear] runs in the sign-out teardown). Nothing here is ever
 * written to disk.
 *
 * - Units of a course: 15 minutes, then asked again.
 * - The tree of a unit with its `ETag`, revalidated on every opening.
 * - Page content: the [MAX_PAGES] pages opened last (LRU), asked again on every opening.
 * - Whether the instance lists the required routes.
 */
class CoursewareSessionCache {
    internal class Site {
        val units = HashMap<String, Pair<Long, List<CoursewareUnit>>>()
        val trees = HashMap<String, Pair<CoursewareTree, String?>>()
        val pages = object : LinkedHashMap<String, CoursewarePage>(MAX_PAGES, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CoursewarePage>?) = size > MAX_PAGES
        }
        var routesPresent: Boolean? = null
    }

    private val sites = HashMap<String, Site>()

    internal fun <T> site(orgId: String, block: Site.() -> T): T = synchronized(sites) {
        sites.getOrPut(orgId) { Site() }.block()
    }

    /** Forgets everything; part of the sign-out teardown. */
    fun clear() = synchronized(sites) { sites.clear() }

    companion object {
        /** Pages kept per site. */
        const val MAX_PAGES = 30

        /** How long a course's unit list counts as current. */
        const val UNITS_TTL_MILLIS = 15 * 60 * 1_000L
        private const val LOAD_FACTOR = 0.75f
    }
}

/**
 * The Courseware of one site: reads through [source], keeps answers in
 * [cache] and decides when an older answer may stand in.
 *
 * `401`, a redirect to the login page, `403` and `404` never bring back an
 * older answer; `403` and `404` also remove it. Offline, `5xx` and a refused
 * answer show what this session loaded before, marked as not current.
 *
 * @param log Receives fixed diagnostic lines only – a failure kind, never a
 *   title, text or id.
 */
class CoursewareRepository(
    private val source: CoursewareSource,
    private val cache: CoursewareSessionCache,
    private val orgId: String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
) {
    /**
     * Whether the instance offers the routes the feature reads. Asked once
     * per session; a listing that cannot be read does not hide the feature
     * (the requests themselves will tell), and is asked again next time.
     */
    suspend fun routesPresent(): Boolean {
        cache.site(orgId) { routesPresent }?.let { return it }
        val routes = try {
            source.routes()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (ignored: Exception) {
            null
        } ?: return true
        val present = CoursewareCapability.REQUIRED_ROUTES.all { it in routes }
        if (!present) log("courseware: required route missing, feature hidden")
        cache.site(orgId) { routesPresent = present }
        return present
    }

    /** The units of [courseId]; from memory for 15 minutes unless [force]. */
    suspend fun units(courseId: String, force: Boolean = false): CoursewareResult<List<CoursewareUnit>> {
        val cached = cache.site(orgId) { units[courseId] }
        if (!force && cached != null && clock() - cached.first in 0 until CoursewareSessionCache.UNITS_TTL_MILLIS) {
            return CoursewareResult.Fresh(cached.second)
        }
        return when (val answer = attempt { source.units(courseId) }) {
            is Attempt.Ok -> {
                cache.site(orgId) { units[courseId] = clock() to answer.value }
                CoursewareResult.Fresh(answer.value)
            }
            is Attempt.Error -> fallBack(answer.failure, cached?.second) { units.remove(courseId) }
        }
    }

    /** The tree of [unit], revalidated with its `ETag`; a `304` reuses the decoded tree. */
    suspend fun tree(unit: CoursewareUnit): CoursewareResult<CoursewareTree> {
        val cached = cache.site(orgId) { trees[unit.id] }
        return when (val answer = attempt { source.tree(unit, cached?.second) }) {
            is Attempt.Ok -> when (val tree = answer.value) {
                CoursewareTreeAnswer.NotModified -> cached?.let { CoursewareResult.Fresh(it.first) }
                    // A 304 without a tree to revalidate cannot happen unless the
                    // cache was cleared in between; ask once more unconditionally.
                    ?: retryUnconditionally(unit)
                is CoursewareTreeAnswer.Changed -> {
                    cache.site(orgId) { trees[unit.id] = tree.tree to tree.etag }
                    CoursewareResult.Fresh(tree.tree)
                }
            }
            is Attempt.Error -> fallBack(answer.failure, cached?.first) { trees.remove(unit.id) }
        }
    }

    private suspend fun retryUnconditionally(unit: CoursewareUnit): CoursewareResult<CoursewareTree> =
        when (val answer = attempt { source.tree(unit, null) }) {
            is Attempt.Ok -> (answer.value as? CoursewareTreeAnswer.Changed)?.let {
                cache.site(orgId) { trees[unit.id] = it.tree to it.etag }
                CoursewareResult.Fresh(it.tree)
            } ?: CoursewareResult.Failed(CoursewareFailure.Rejected)
            is Attempt.Error -> CoursewareResult.Failed(answer.failure)
        }

    /** The content of page [elementId], asked anew on every call. */
    suspend fun page(elementId: String): CoursewareResult<CoursewarePage> {
        if (!CoursewareIds.isElementId(elementId)) return CoursewareResult.Failed(CoursewareFailure.NotFound)
        val cached = cache.site(orgId) { pages[elementId] }
        return when (val answer = attempt { source.page(elementId) }) {
            is Attempt.Ok -> {
                cache.site(orgId) { pages[elementId] = answer.value }
                CoursewareResult.Fresh(answer.value)
            }
            is Attempt.Error -> fallBack(answer.failure, cached) { pages.remove(elementId) }
        }
    }

    /** The page this session last loaded for [elementId], without asking. */
    fun cachedPage(elementId: String): CoursewarePage? = cache.site(orgId) { pages[elementId] }

    /** Metadata of a file; not kept. */
    suspend fun file(fileId: String): CoursewareResult<CoursewareFileInfo> {
        if (!CoursewareIds.isFileId(fileId)) return CoursewareResult.Failed(CoursewareFailure.NotFound)
        return when (val answer = attempt { source.file(fileId) }) {
            is Attempt.Ok -> CoursewareResult.Fresh(answer.value)
            is Attempt.Error -> CoursewareResult.Failed(answer.failure)
        }
    }

    private fun <T> fallBack(
        failure: CoursewareFailure,
        cached: T?,
        remove: CoursewareSessionCache.Site.() -> Unit,
    ): CoursewareResult<T> {
        log("courseware: request failed ($failure)")
        if (failure.withdrawsAccess) cache.site(orgId) { remove() }
        return if (failure.allowsStale && cached != null) {
            CoursewareResult.Stale(cached, failure)
        } else {
            CoursewareResult.Failed(failure)
        }
    }

    private sealed interface Attempt<out T> {
        data class Ok<T>(val value: T) : Attempt<T>

        data class Error(val failure: CoursewareFailure) : Attempt<Nothing>
    }

    private suspend fun <T> attempt(block: suspend () -> T): Attempt<T> = try {
        Attempt.Ok(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failed: CoursewareException) {
        Attempt.Error(failed.failure)
    } catch (ignored: Exception) {
        // A source that broke its contract; nothing usable came back.
        Attempt.Error(CoursewareFailure.Other)
    }
}
