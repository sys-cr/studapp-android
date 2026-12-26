// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.domain.courseware.CoursewareDecoder
import de.studapp2.open.core.domain.courseware.CoursewareElement
import de.studapp2.open.core.domain.courseware.CoursewareException
import de.studapp2.open.core.domain.courseware.CoursewareFailure
import de.studapp2.open.core.domain.courseware.CoursewareFileInfo
import de.studapp2.open.core.domain.courseware.CoursewareIds
import de.studapp2.open.core.domain.courseware.CoursewarePage
import de.studapp2.open.core.domain.courseware.CoursewarePurpose
import de.studapp2.open.core.domain.courseware.CoursewareSource
import de.studapp2.open.core.domain.courseware.CoursewareTreeAnswer
import de.studapp2.open.core.domain.courseware.CoursewareUnit
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.time.OffsetDateTime

/**
 * Reads Courseware from the core JSON:API of the instance.
 *
 * - Units: `GET /courses/{id}/courseware-units?include=structural-element`, 50 per page.
 * - Tree: `GET /courseware-structural-elements/{root}/descendants`, 200 per page,
 *   conditional with `If-None-Match`. Never `/children`: that route does not
 *   check who may read a page.
 * - Page: `GET /courseware-structural-elements/{id}?include=containers,containers.blocks`.
 * - File: `GET /file-refs/{id}`.
 *
 * Every answer is limited to [MAX_RESPONSE_BYTES]; paging follows
 * `links.next` on the instance's origin only. Ids are checked again here and
 * go into the path as single encoded segments.
 */
class CoursewareClient(private val client: JsonApiClient) : CoursewareSource {

    override suspend fun routes(): Set<String>? = call {
        val body = client.fetchBoundedDocument("/discovery", maxBytes = MAX_RESPONSE_BYTES)
        val document = (body as? BoundedDocument.Body)?.document ?: return@call null
        routesOf(document)
    }

    override suspend fun units(courseId: String): List<CoursewareUnit> = call {
        if (!CoursewareIds.isCourseId(courseId)) throw CoursewareException(CoursewareFailure.NotFound)
        val pages = allPages(
            "/courses/${segment(courseId)}/courseware-units",
            mapOf("include" to "structural-element", "page[limit]" to UNITS_PAGE.toString()),
        )
        // Shown and kept as the whole list, a cut one would hide units.
        if (pages.more) throw CoursewareException(CoursewareFailure.Rejected)
        CoursewareDecoder.units(pages.data, pages.included)
    }

    override suspend fun tree(unit: CoursewareUnit, etag: String?): CoursewareTreeAnswer = call {
        val rootId = CoursewareIds.elementIdOrNull(unit.rootId) ?: throw CoursewareException(CoursewareFailure.NotFound)
        val first = client.fetchBoundedDocument(
            "/courseware-structural-elements/${segment(rootId)}/descendants",
            mapOf("page[limit]" to TREE_PAGE.toString()),
            ifNoneMatch = etag,
            maxBytes = MAX_RESPONSE_BYTES,
        )
        val body = when (first) {
            BoundedDocument.NotModified -> return@call CoursewareTreeAnswer.NotModified
            is BoundedDocument.Body -> first
        }
        val pages = collect(body, maxItems = CoursewareDecoder.MAX_TREE_PAGES + 1)
        val root = CoursewareElement(
            id = rootId,
            title = unit.title,
            position = 0,
            parentId = null,
            canVisit = unit.rootCanVisit,
            purpose = CoursewarePurpose.Content,
        )
        val tree = CoursewareDecoder.tree(unit.id, root, pages.data, pages.more)
        // Only a tree that fits one answer can be revalidated by its first page's tag.
        CoursewareTreeAnswer.Changed(tree, body.etag.takeIf { pages.single })
    }

    override suspend fun page(elementId: String): CoursewarePage = call {
        val id = CoursewareIds.elementIdOrNull(elementId) ?: throw CoursewareException(CoursewareFailure.NotFound)
        val document = body(
            client.fetchBoundedDocument(
                "/courseware-structural-elements/${segment(id)}",
                mapOf("include" to "containers,containers.blocks"),
                maxBytes = MAX_RESPONSE_BYTES,
            ),
        )
        val data = document["data"] as? JsonObject ?: throw CoursewareException(CoursewareFailure.Rejected)
        CoursewareDecoder.page(data, included(document)) ?: throw CoursewareException(CoursewareFailure.Rejected)
    }

    override suspend fun file(fileId: String): CoursewareFileInfo = call {
        val id = CoursewareIds.fileIdOrNull(fileId) ?: throw CoursewareException(CoursewareFailure.NotFound)
        val document = body(client.fetchBoundedDocument("/file-refs/${segment(id)}", maxBytes = MAX_RESPONSE_BYTES))
        fileInfo(id, document) ?: throw CoursewareException(CoursewareFailure.Rejected)
    }

    // ── Paging ──────────────────────────────────────────────────────────────

    private class Pages(
        val data: List<JsonObject>,
        val included: List<JsonObject>,
        val more: Boolean,
        val single: Boolean,
    )

    private suspend fun allPages(path: String, params: Map<String, String>): Pages {
        val first = body(client.fetchBoundedDocument(path, params, maxBytes = MAX_RESPONSE_BYTES))
        return collect(BoundedDocument.Body(first, null), maxItems = Int.MAX_VALUE)
    }

    private suspend fun collect(first: BoundedDocument.Body, maxItems: Int): Pages {
        val data = ArrayList<JsonObject>()
        val included = LinkedHashMap<String, JsonObject>()
        var document = first.document
        var pages = 1
        while (true) {
            data += (document["data"] as? JsonArray ?: throw CoursewareException(CoursewareFailure.Rejected))
                .mapNotNull { it as? JsonObject }
            included(document).forEach { included.putIfAbsent("${it.text("type")}:${it.text("id")}", it) }
            val next = nextLink(document)
            if (next == null || data.size >= maxItems || pages >= MAX_PAGES) {
                return Pages(data, included.values.toList(), more = next != null, single = pages == 1 && next == null)
            }
            // A next link to another origin ends the walk; what was read so far is cut, not wrong.
            val following = client.fetchBoundedNext(next, MAX_RESPONSE_BYTES)
                ?: return Pages(data, included.values.toList(), more = true, single = false)
            document = body(following)
            pages++
        }
    }

    // ── Decoding helpers ────────────────────────────────────────────────────

    private fun body(document: BoundedDocument): JsonObject = (document as? BoundedDocument.Body)?.document
        ?: throw CoursewareException(CoursewareFailure.Rejected)

    private fun included(document: JsonObject): List<JsonObject> =
        (document["included"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    private fun nextLink(document: JsonObject): String? =
        ((document["links"] as? JsonObject)?.get("next") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun segment(id: String): String = id.encodeURLPathPart()

    /** Runs a read and turns every failure into a [CoursewareException]. */
    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (known: CoursewareException) {
        throw known
    } catch (api: JsonApiException) {
        throw CoursewareException(failureOf(api.httpStatus), api)
    } catch (redirected: RedirectedResponseException) {
        throw CoursewareException(CoursewareFailure.Unauthorized, redirected)
    } catch (refused: ResponseTooLargeException) {
        throw CoursewareException(CoursewareFailure.Rejected, refused)
    } catch (refused: UnreadableResponseException) {
        throw CoursewareException(CoursewareFailure.Rejected, refused)
    } catch (transport: IOException) {
        throw CoursewareException(CoursewareFailure.Offline, transport)
    }

    internal companion object {
        /** Largest JSON:API answer the feature accepts (5 MiB). */
        const val MAX_RESPONSE_BYTES = 5L * 1_024 * 1_024
        const val UNITS_PAGE = 50
        const val TREE_PAGE = 200

        /** Runaway guard for `links.next`, as in [JsonApiClient]. */
        const val MAX_PAGES = 500
        private const val UNAUTHORIZED = 401
        private const val FORBIDDEN = 403
        private const val NOT_FOUND = 404
        private const val TOO_MANY = 429
        private val SERVER = 500..599

        fun failureOf(status: Int): CoursewareFailure = when (status) {
            UNAUTHORIZED -> CoursewareFailure.Unauthorized
            FORBIDDEN -> CoursewareFailure.Forbidden
            NOT_FOUND -> CoursewareFailure.NotFound
            TOO_MANY -> CoursewareFailure.Server
            in SERVER -> CoursewareFailure.Server
            else -> CoursewareFailure.Other
        }

        private fun epochSeconds(iso: String?): Long =
            iso?.let { runCatching { OffsetDateTime.parse(it).toEpochSecond() }.getOrNull() } ?: 0L

        /** `METHOD /pattern` for every route of a `/discovery` answer, without the `/v1` prefix. */
        fun routesOf(document: JsonObject): Set<String> = (document["data"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.get("attributes") as? JsonObject }
            .flatMap { attributes ->
                val pattern = (attributes["pattern"] as? JsonPrimitive)?.contentOrNull?.removePrefix("/v1")
                    ?: return@flatMap emptyList()
                (attributes["methods"] as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    .map { method -> "${method.uppercase()} $pattern" }
            }
            .toSet()

        /** File metadata of a `file-refs` document, or null when it is not one. */
        fun fileInfo(id: String, document: JsonObject): CoursewareFileInfo? {
            val data = document["data"] as? JsonObject ?: return null
            if ((data["id"] as? JsonPrimitive)?.contentOrNull != id) return null
            val attributes = data["attributes"]?.let { it as? JsonObject } ?: return null
            fun text(key: String) = (attributes[key] as? JsonPrimitive)?.contentOrNull
            return CoursewareFileInfo(
                id = id,
                name = text("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null,
                mimeType = text("mime-type"),
                size = (attributes["filesize"] as? JsonPrimitive)?.longOrNull ?: 0L,
                changedAt = epochSeconds(text("chdate")),
                isDownloadable = (attributes["is-downloadable"] as? JsonPrimitive)?.booleanOrNull ?: false,
            )
        }
    }
}
