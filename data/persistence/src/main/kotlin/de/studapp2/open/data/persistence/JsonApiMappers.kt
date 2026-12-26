// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import de.studapp2.open.core.domain.CatalogueNode
import de.studapp2.open.core.domain.CourseMember
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import de.studapp2.open.data.persistence.entity.AnnouncementEntity
import de.studapp2.open.data.persistence.entity.CourseEntity
import de.studapp2.open.data.persistence.entity.EventEntity
import de.studapp2.open.data.persistence.entity.FileRefEntity
import de.studapp2.open.data.persistence.entity.FolderEntity
import de.studapp2.open.data.persistence.entity.MessageEntity
import de.studapp2.open.data.persistence.entity.ScheduleSlotEntity
import de.studapp2.open.data.persistence.entity.SemesterEntity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Extracts the linked resource id from a to-one relationship, e.g.
 * `relationships.course.data.id`. Returns null if the relationship is absent,
 * is a to-many array, or has a null `data`.
 */
internal fun JsonApiResourceObject.relId(name: String): String? {
    val rel = (relationships?.get(name) as? JsonObject) ?: return null
    val data = (rel["data"] as? JsonObject) ?: return null
    return data["id"]?.jsonPrimitive?.contentOrNull
}

/** The linked resource ids of a to-many relationship; null when the server sent none. */
internal fun JsonApiResourceObject.relIds(name: String): List<String>? {
    val rel = (relationships?.get(name) as? JsonObject) ?: return null
    val data = (rel["data"] as? JsonArray) ?: return null
    return data.mapNotNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull }
}

/**
 * For **any** `course-memberships` resource, returns the linked user id –
 * used to collect all recipients for a lecturer mass-mail (Rundmail).
 */
fun JsonApiResourceObject.membershipUserId(): String? {
    if (type != "course-memberships") return null
    return relId("user")
}

/**
 * For **any** `course-memberships` resource, returns the linked course id – the
 * person's membership, whatever their role in the course.
 */
fun JsonApiResourceObject.membershipCourseId(): String? {
    if (type != "course-memberships") return null
    return relId("course")
}

/**
 * For a `course-memberships` resource, returns `(courseId, colorGroup)` where the
 * group is the user's Stud.IP course-colour group (`seminar_user.gruppe`, 0–8).
 * Every group, 0 included, is a colour. Returns null when the group is missing or
 * has no Stud.IP colour. Used to mirror the user's per-course colour, like iOS.
 */
fun JsonApiResourceObject.membershipColorGroup(): Pair<String, Int>? {
    if (type != "course-memberships") return null
    val courseId = relId("course") ?: return null
    val group = attributes?.get("group")?.jsonPrimitive
        ?.let { it.longOrNull?.toInt() ?: it.contentOrNull?.toIntOrNull() } ?: return null
    return if (group in 0..8) courseId to group else null
}

/**
 * Maps **any** `course-memberships` resource to a [de.studapp2.open.core.domain.CourseMember]
 * (participant roster): `label` → name (fallback user id), `permission` → role.
 */
fun JsonApiResourceObject.courseMemberInfo(users: Map<String, JsonApiResourceObject>): CourseMember? {
    if (type != "course-memberships") return null
    val uid = relId("user") ?: id
    val userAttrs = users[uid]?.attributes
    fun userField(key: String) = userAttrs?.get(key)?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    // The membership `label` is usually blank – resolve the real name from the
    // included user (`formatted-name`, then `given + family`), falling back to
    // the label and finally the id.
    val name = userField("formatted-name")
        ?: listOfNotNull(userField("given-name"), userField("family-name"))
            .joinToString(" ").takeIf { it.isNotBlank() }
        ?: attributes?.get("label")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        ?: uid
    val perm = attributes?.get("permission")?.jsonPrimitive?.contentOrNull ?: "user"
    return CourseMember(
        id = uid,
        name = name,
        permission = perm,
        email = userField("email"),
    )
}

/** Maps a `tree-node` resource to a [CatalogueNode] (VV-tree), or null on mismatch. */
fun JsonApiResourceObject.toCatalogueNode(): CatalogueNode? {
    if (type != "tree-node") return null
    val attrs = attributes ?: return null
    return CatalogueNode(
        id = id,
        name = attrs["name"]?.jsonPrimitive?.contentOrNull ?: return null,
        hasChildren = attrs["has-children"]?.jsonPrimitive?.booleanOrNull ?: false,
        // Defaults to true when the server does not expose the field,
        // matching the iOS StudyAreaResource decoder.
        visible = attrs["visible"]?.jsonPrimitive?.booleanOrNull ?: true,
    )
}

/**
 * For a `course-memberships` resource, returns the linked course id **iff** the
 * user's `permission` is a teaching role (dozent/tutor); else null. Drives .
 */
fun JsonApiResourceObject.teachingCourseId(): String? {
    if (type != "course-memberships") return null
    val perm = attributes?.get("permission")?.jsonPrimitive?.contentOrNull
    if (perm != "dozent" && perm != "tutor") return null
    return relId("course")
}

/**
 * Query parameters for the user's course list (`/users/{id}/courses`). The
 * `sem-class` include makes Stud.IP put the class id into
 * `relationships.sem-class.data`; without it the relationship only carries
 * links and study groups cannot be told apart.
 */
fun courseListParams(semesterId: String?): Map<String, String> = buildMap {
    put("include", "sem-class")
    if (!semesterId.isNullOrBlank()) put("filter[semester]", semesterId)
}

/**
 * Stud.IP course class (`sem_classes`) that standard installs create for study
 * groups. The JSON:API does not expose `studygroup_mode`, so the id is matched.
 */
internal const val STUDY_GROUP_SEM_CLASS_ID = "99"

/** Path fragment of the default avatar Stud.IP serves for a study group without a picture. */
internal const val STUDY_GROUP_AVATAR_MARKER = "/avatars/course/studygroup_"

/**
 * Whether a `courses` resource is a study group (same rule as iOS): its
 * `sem-class` is [STUDY_GROUP_SEM_CLASS_ID] (needs `include=sem-class`), or its
 * `meta.avatar.small` is the default study-group avatar. `course-type` is null
 * on Stud.IP 6.3 for every course and is therefore not consulted.
 */
internal fun JsonApiResourceObject.isStudyGroupCourse(): Boolean {
    if (relId("sem-class") == STUDY_GROUP_SEM_CLASS_ID) return true
    val avatar = (meta?.get("avatar") as? JsonObject)?.get("small") as? JsonPrimitive
    return avatar?.contentOrNull?.contains(STUDY_GROUP_AVATAR_MARKER) == true
}

/** Path fragment of the default avatar Stud.IP serves for a course without a picture. */
internal const val NO_COURSE_AVATAR_MARKER = "/avatars/course/nobody_"

/**
 * The picture a course set in Stud.IP, from `meta.avatar` (medium first, as for
 * people). The defaults Stud.IP serves for courses and study groups without a
 * picture count as none, so the app shows the course's monogram instead.
 */
internal fun JsonApiResourceObject.courseAvatarUrl(): String? {
    val avatar = meta?.get("avatar") as? JsonObject ?: return null
    val url = listOf("medium", "normal", "small")
        .firstNotNullOfOrNull { (avatar[it] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
        ?: return null
    return url.takeUnless { NO_COURSE_AVATAR_MARKER in it || STUDY_GROUP_AVATAR_MARKER in it }
}

/** Maps a JSON:API resource object to a [CourseEntity], or returns null if the type or required fields do not match. */
fun JsonApiResourceObject.toCourseEntity(orgId: String, semesterId: String?): CourseEntity? {
    if (type != "courses") return null
    val attrs = attributes ?: return null
    return CourseEntity(
        id = id,
        number = attrs["course-number"]?.jsonPrimitive?.contentOrNull,
        title = attrs["title"]?.jsonPrimitive?.contentOrNull ?: return null,
        subtitle = attrs["subtitle"]?.jsonPrimitive?.contentOrNull,
        description = attrs["description"]?.jsonPrimitive?.contentOrNull,
        courseType = attrs["course-type"]?.jsonPrimitive?.contentOrNull,
        location = attrs["location"]?.jsonPrimitive?.contentOrNull,
        semesterId = semesterId,
        orgId = orgId,
        colorGroup = null,
        isStudyGroup = isStudyGroupCourse(),
        avatarUrl = courseAvatarUrl(),
    )
}

/**
 * Maps a JSON:API resource object to an [AnnouncementEntity], or returns null
 * if the type or required fields do not match.
 */
fun JsonApiResourceObject.toAnnouncementEntity(orgId: String): AnnouncementEntity? {
    if (type != "news") return null
    val attrs = attributes ?: return null
    return AnnouncementEntity(
        id = id,
        title = attrs["title"]?.jsonPrimitive?.contentOrNull ?: return null,
        content = attrs["content"]?.jsonPrimitive?.contentOrNull ?: "",
        mkdate = attrs["mkdate"]?.jsonPrimitive?.let(::epochSeconds) ?: 0L,
        // Stud.IP 6.2 exposes the expiry as `publication-end` (ISO-8601);
        // `expire` is read as a fallback for servers that still send it.
        expire = (attrs["publication-end"] ?: attrs["expire"])?.jsonPrimitive?.let(::epochSeconds),
        authorId = relId("author") ?: relId("user"),
        courseId = relId("course") ?: relId("range"),
        orgId = orgId,
    )
}

/** Maps a JSON:API resource object to an [EventEntity], or returns null if the type or required fields do not match. */
fun JsonApiResourceObject.toEventEntity(orgId: String): EventEntity? {
    // Stud.IP 6.2 returns `course-events` for the user's events feed; some
    // instances also expose a plain `events` type – accept both.
    if (type != "events" && type != "course-events") return null
    val attrs = attributes ?: return null
    return EventEntity(
        id = id,
        title = attrs["title"]?.jsonPrimitive?.contentOrNull,
        description = attrs["description"]?.jsonPrimitive?.contentOrNull,
        start = attrs["start"]?.jsonPrimitive?.let(::epochSeconds) ?: return null,
        end = attrs["end"]?.jsonPrimitive?.let(::epochSeconds) ?: return null,
        location = attrs["location"]?.jsonPrimitive?.contentOrNull,
        courseId = relId("course") ?: relId("range"),
        eventType = attrs["event-type"]?.jsonPrimitive?.contentOrNull,
        orgId = orgId,
        isCancelled = attrs["is-cancelled"]?.jsonPrimitive?.booleanOrNull
            ?: (attrs["cancelled"]?.jsonPrimitive?.contentOrNull == "true"),
        categories = attrs["categories"].parseCategories(),
    )
}

/**
 * Maps an entry of the app-connect calendar route (`userEvents`): a
 * `course-events` date, whose course is its `owner`, or a personal
 * `calendar-events` entry, which belongs to no course. Null for anything else.
 */
fun JsonApiResourceObject.toUserEventEntity(orgId: String): EventEntity? = when (type) {
    "course-events" -> toEventEntity(orgId)?.copy(courseId = ownerCourseId())
    "calendar-events" -> copy(type = "events").toEventEntity(orgId)?.copy(courseId = null)
    else -> null
}

/**
 * The person's colour group of the course a calendar-route date belongs to,
 * as course id → group (0–8, 0 is a colour too); null when the entry carries
 * none.
 */
fun JsonApiResourceObject.userEventColorGroup(): Pair<String, Int>? {
    if (type != "course-events") return null
    val courseId = ownerCourseId() ?: return null
    val group = attributes?.intAttr("color") ?: return null
    return if (group in 0..MAX_COLOR_GROUP) courseId to group else null
}

/** The `owner` of a calendar-route date when that is a course. */
private fun JsonApiResourceObject.ownerCourseId(): String? {
    val data = (relationships?.get("owner") as? JsonObject)?.get("data") as? JsonObject ?: return null
    if (data["type"]?.jsonPrimitive?.contentOrNull != "courses") return null
    return data["id"]?.jsonPrimitive?.contentOrNull
}

private const val MAX_COLOR_GROUP = 8

/**
 * Stud.IP 6.2 emits `attributes.categories` as either a JSON array
 * (`["Vorlesung","Übung"]`) or a single comma-separated string (`"Vorlesung,Übung"`
 * or `""`) for legacy compatibility. Normalises both to a comma-joined string for
 * storage, or null when empty.
 */
private fun JsonElement?.parseCategories(): String? {
    val items = when (this) {
        is JsonArray -> mapNotNull { it.jsonPrimitive.contentOrNull }
        is JsonPrimitive -> contentOrNull?.split(",").orEmpty()
        else -> emptyList()
    }.map { it.trim() }.filter { it.isNotEmpty() }
    return items.takeIf { it.isNotEmpty() }?.joinToString(",")
}

/**
 * Maps a JSON:API resource object to a [FolderEntity], or null on type mismatch.
 *
 * [parentFolderId] defaults to the `parent` relationship the payload carries.
 * `GET /courses/{id}/folders` returns a course's folders at **every** depth in
 * one flat list, so a caller that dictated `null` there would file every
 * subfolder as a top-level one.
 */
fun JsonApiResourceObject.toFolderEntity(
    orgId: String,
    courseId: String?,
    parentFolderId: String? = relId("parent"),
): FolderEntity? {
    if (type != "folders") return null
    val attrs = attributes ?: return null
    return FolderEntity(
        id = id,
        orgId = orgId,
        parentFolderId = parentFolderId,
        courseId = courseId,
        name = attrs["name"]?.jsonPrimitive?.contentOrNull ?: return null,
        description = attrs["description"]?.jsonPrimitive?.contentOrNull,
        mkdate = attrs["mkdate"]?.jsonPrimitive?.let(::epochSeconds) ?: 0L,
        chdate = attrs["chdate"]?.jsonPrimitive?.let(::epochSeconds) ?: 0L,
        // Server authority (Stud.IP `attributes.is-readable` / `is-writable`).
        // Default readable (most folders are) but NOT writable (upload is the rarer grant).
        isReadable = attrs["is-readable"]?.jsonPrimitive?.booleanOrNull ?: true,
        isWritable = attrs["is-writable"]?.jsonPrimitive?.booleanOrNull ?: false,
    )
}

/** Maps a JSON:API resource object to a [FileRefEntity], or null on type mismatch. */
fun JsonApiResourceObject.toFileRefEntity(orgId: String, folderId: String, courseId: String?): FileRefEntity? {
    if (type != "file-refs") return null
    val attrs = attributes ?: return null
    return FileRefEntity(
        id = id,
        orgId = orgId,
        folderId = folderId,
        courseId = courseId,
        name = attrs["name"]?.jsonPrimitive?.contentOrNull ?: return null,
        description = attrs["description"]?.jsonPrimitive?.contentOrNull,
        mimeType = attrs["mime-type"]?.jsonPrimitive?.contentOrNull,
        size = attrs["filesize"]?.jsonPrimitive?.longOrNull ?: 0L,
        isDownloadable = attrs["is-downloadable"]?.jsonPrimitive?.booleanOrNull ?: false,
        isReadable = attrs["is-readable"]?.jsonPrimitive?.booleanOrNull ?: true,
        // The actual download path lives in the resource `meta` block
        // (e.g. "/sendfile.php?type=0&file_id=...&file_name=..."), not in attributes.
        downloadUrl = meta?.get("download-url")?.jsonPrimitive?.contentOrNull,
        mkdate = attrs["mkdate"]?.jsonPrimitive?.let(::epochSeconds) ?: 0L,
        chdate = attrs["chdate"]?.jsonPrimitive?.let(::epochSeconds) ?: 0L,
        ownerId = relId("owner") ?: relId("user"),
    )
}

/**
 * Maps a weekly recurring schedule item to a [ScheduleSlotEntity], or null on
 * mismatch: a course date (`seminar-cycle-dates`) or a personal entry the user
 * added in Stud.IP (`schedule-entries`, no course, no room). Times arrive as
 * "HH:mm" strings; weekday is 1 = Monday … 5 = Friday.
 */
fun JsonApiResourceObject.toScheduleSlotEntity(orgId: String, semesterId: String): ScheduleSlotEntity? {
    val personal = type == "schedule-entries"
    if (!personal && type != "seminar-cycle-dates") return null
    val attrs = attributes ?: return null
    val start = attrs.minutesAttr("start") ?: return null
    val end = attrs.minutesAttr("end") ?: return null
    val weekday = attrs.intAttr("weekday") ?: return null
    return ScheduleSlotEntity(
        id = id,
        orgId = orgId,
        semesterId = semesterId,
        title = attrs["title"]?.jsonPrimitive?.contentOrNull ?: return null,
        weekday = weekday,
        startMinutes = start,
        endMinutes = end,
        location = if (personal) null else attrs.joinedStrings("locations")?.ifBlank { null },
        courseId = if (personal) null else owningCourseId(),
    )
}

/**
 * Stud.IP exposes a course date's course as `relationships.owner`
 * (`{"owner":{"data":{"type":"courses","id":…}}}`), not as `course`. Without it
 * the block would hash its own id, so one course would show different colours in the
 * timetable and the course list, and a slot tap could not resolve to its course.
 * `course`/`range` stay as tolerant fallbacks.
 */
private fun JsonApiResourceObject.owningCourseId(): String? = relId("owner") ?: relId("course") ?: relId("range")

/** Reads an "HH:mm" attribute as minutes since midnight, or null. */
private fun JsonObject.minutesAttr(key: String): Int? = this[key]?.jsonPrimitive?.contentOrNull?.let(::hhmmToMinutes)

/** Reads an integer attribute delivered either as a JSON number or as a numeric string. */
private fun JsonObject.intAttr(key: String): Int? = this[key]?.jsonPrimitive?.let {
    it.longOrNull?.toInt() ?: it.contentOrNull?.toIntOrNull()
}

/** Joins the string entries of an array attribute with ", ", or null when it is not an array. */
private fun JsonObject.joinedStrings(key: String): String? = (this[key] as? JsonArray)
    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    ?.joinToString(", ")

/** Parses an "HH:mm" or "HH:mm:ss" wall-clock string to minutes since midnight, or null. */
private fun hhmmToMinutes(s: String): Int? {
    val parts = s.split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
    return h * 60 + m
}

/** Maps a JSON:API resource object to a [MessageEntity], or null if type/required fields mismatch. */
fun JsonApiResourceObject.toMessageEntity(orgId: String): MessageEntity? {
    if (type != "messages") return null
    val attrs = attributes ?: return null
    return MessageEntity(
        id = id,
        orgId = orgId,
        subject = attrs["subject"]?.jsonPrimitive?.contentOrNull ?: "",
        senderId = relId("sender") ?: relId("from"),
        senderName = attrs["sender-name"]?.jsonPrimitive?.contentOrNull,
        isRead = attrs["is-read"]?.jsonPrimitive?.booleanOrNull ?: false,
        mkdate = attrs["mkdate"]?.jsonPrimitive?.let(::epochSeconds) ?: 0L,
    )
}

/** Type-safe string read: `jsonPrimitive` THROWS on an object/array (e.g. the
 * `meta.avatar` object), so a nested value would otherwise tank the whole decode. */
internal fun jsonStr(e: JsonElement?): String? = (e as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

/** First non-blank string value across the given attribute keys. */
private fun JsonObject.firstStr(vararg keys: String): String? = keys.firstNotNullOfOrNull { jsonStr(this[it]) }

/** Resolves the display name across the Stud.IP 6.2 spellings, with given/family fallback. */
private fun resolveFullName(attrs: JsonObject, given: String, family: String): String {
    val formatted = attrs.firstStr("formatted-name", "formatted_name", "name", "fullname")
        ?: listOf(given, family).filter { it.isNotBlank() }.joinToString(" ")
    return formatted
}

/**
 * Resolves the avatar URL from a string attribute, a string in `meta`, or the
 * Stud.IP 6.2 `meta.avatar` object {small,medium,normal}. Of the object the
 * medium picture comes first: the app shows avatars small, and Stud.IP pads a
 * small upload with a transparent border in the normal size only.
 */
internal fun resolveAvatarUrl(attrs: JsonObject, meta: JsonObject?): String? {
    val avatarObj = meta?.get("avatar") as? JsonObject
    return attrs.firstStr("avatar-url", "avatar_url", "avatar-original", "avatar")
        ?: jsonStr(meta?.get("avatar-url"))
        ?: jsonStr(meta?.get("avatar"))
        ?: avatarObj?.let { jsonStr(it["medium"]) ?: jsonStr(it["normal"]) ?: jsonStr(it["small"]) }
}

/**
 * Maps a `users` resource (`/users/me`) to a [UserProfile]. Decodes defensively
 * across the Stud.IP 6.2 attribute spellings (formatted-name vs given/family),
 * and reads the avatar URL from either attributes or the resource `meta` block.
 */
fun JsonApiResourceObject.toUserProfile(orgId: String): UserProfile? {
    if (type != "users") return null
    val attrs = attributes ?: return null
    val given = attrs.firstStr("given-name", "given_name", "first-name", "vorname") ?: ""
    val family = attrs.firstStr("family-name", "family_name", "last-name", "nachname") ?: ""
    val formatted = resolveFullName(attrs, given, family)
    return UserProfile(
        id = id,
        username = attrs.firstStr("username", "uid") ?: "",
        fullName = formatted.ifBlank { attrs.firstStr("username") ?: id },
        firstName = given,
        lastName = family,
        email = attrs.firstStr("email", "email-address"),
        avatarUrl = resolveAvatarUrl(attrs, meta),
        roles = resolveRoles(attrs),
        orgId = orgId,
    )
}

/** Reads the permission/roles attribute (single value across spellings) as a set. */
private fun resolveRoles(attrs: JsonObject): Set<String> {
    val role = jsonStr(attrs["permission"] ?: attrs["permissions"] ?: attrs["perms"])
    return role?.let { setOf(it) } ?: emptySet()
}

/**
 * Best-effort display name for a `users` resource. Used to resolve the message
 * sender (delivered as a `sender` **relationship**, so the name only arrives via
 * `?include=sender` in the compound document, never as an attribute).
 */
fun JsonApiResourceObject.userDisplayName(): String? {
    if (type != "users") return null
    val attrs = attributes ?: return null
    fun a(vararg keys: String): String? = keys.firstNotNullOfOrNull {
        attrs[it]?.jsonPrimitive?.contentOrNull?.takeIf { v -> v.isNotBlank() }
    }
    a("formatted-name", "formatted_name", "name", "fullname")?.let { return it }
    val given = a("given-name", "given_name", "first-name", "vorname") ?: ""
    val family = a("family-name", "family_name", "last-name", "nachname") ?: ""
    return listOf(given, family).filter { it.isNotBlank() }.joinToString(" ")
        .ifBlank { a("username", "uid") }
}

/** Maps a JSON:API resource object to a [SemesterEntity], or null if type/required fields mismatch. */
fun JsonApiResourceObject.toSemesterEntity(orgId: String): SemesterEntity? {
    if (type != "semesters") return null
    val attrs = attributes ?: return null
    return SemesterEntity(
        id = id,
        title = attrs["title"]?.jsonPrimitive?.contentOrNull ?: return null,
        token = attrs["token"]?.jsonPrimitive?.contentOrNull ?: "",
        begin = attrs["start"]?.jsonPrimitive?.let(::epochSeconds) ?: 0L,
        end = attrs["end"]?.jsonPrimitive?.let(::epochSeconds) ?: 0L,
        isCurrent = attrs["is-current"]?.jsonPrimitive?.booleanOrNull ?: false,
        visible = attrs["visible"]?.jsonPrimitive?.booleanOrNull ?: true,
        orgId = orgId,
    )
}

/**
 * Dual-mode date parser. Stud.IP is inconsistent: some endpoints send Unix epoch
 * numbers, others ISO-8601 strings (e.g. "2025-04-01T00:00:00+02:00"). Returns
 * epoch seconds, or 0 if unparseable.
 */
internal fun epochSeconds(p: JsonPrimitive): Long {
    p.longOrNull?.let { return it }
    val s = p.contentOrNull ?: return 0L
    s.toLongOrNull()?.let { return it }
    return runCatching {
        OffsetDateTime.parse(s).toEpochSecond()
    }.getOrElse {
        runCatching { Instant.parse(s).epochSecond }.getOrDefault(0L)
    }
}
