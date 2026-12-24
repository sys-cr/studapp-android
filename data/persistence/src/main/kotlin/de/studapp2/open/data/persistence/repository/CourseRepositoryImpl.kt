// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.CourseMember
import de.studapp2.open.core.domain.Lecturer
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.courseListParams
import de.studapp2.open.data.persistence.courseMemberInfo
import de.studapp2.open.data.persistence.dao.CourseDao
import de.studapp2.open.data.persistence.entity.CourseEntity
import de.studapp2.open.data.persistence.membershipColorGroup
import de.studapp2.open.data.persistence.membershipCourseId
import de.studapp2.open.data.persistence.teachingCourseId
import de.studapp2.open.data.persistence.toCourseEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

class CourseRepositoryImpl(
    private val courseDao: CourseDao,
    private val jsonApiClient: JsonApiClient,
) : CourseRepository {

    override fun getCoursesForSemester(semesterId: String, orgId: String): Flow<List<Course>> {
        // No semester selected yet → show all enrolled courses for the org.
        val source = if (semesterId.isBlank()) {
            courseDao.getAllForOrg(orgId)
        } else {
            courseDao.getCoursesBySemester(semesterId, orgId)
        }
        return source.map { entities -> entities.map(CourseEntity::toDomain) }
    }

    override fun getStudyGroups(orgId: String): Flow<List<Course>> =
        courseDao.getStudyGroupsForOrg(orgId).map { entities ->
            entities.map(CourseEntity::toDomain)
        }

    override fun getAllCourses(orgId: String): Flow<List<Course>> = courseDao.getAllForOrg(orgId).map { entities ->
        entities.map(CourseEntity::toDomain)
    }

    override suspend fun syncCoursesForSemester(semesterId: String, orgId: String) {
        // Stud.IP scopes courses under the real user id; "me" 404s on sub-routes.
        val userId = jsonApiClient.currentUserId() ?: throw IOException("user id not resolved")
        val fresh = mutableListOf<CourseEntity>()
        jsonApiClient.paginate("/users/$userId/courses", extraParams = courseListParams(semesterId)) { res ->
            res.toCourseEntity(orgId, semesterId.ifBlank { null })
        }.collect { fresh.addAll(it) }

        // Mirror the user's per-course colour: read the colour group from the
        // user's memberships and store it with the course. Atomic with the
        // course write. If the membership read fails, the stored colours are
        // kept rather than wiped until the next successful sync.
        val groups = suspendCatching {
            val map = mutableMapOf<String, Int>()
            jsonApiClient.paginate("/users/$userId/course-memberships") { it.membershipColorGroup() }
                .collect { page -> page.forEach { (cid, g) -> map[cid] = g } }
            map
        }.getOrNull()
        val stored = courseDao.getAllForOrg(orgId).first().associateBy { it.id }
        val colored = fresh.map { e ->
            val before = stored[e.id]
            when {
                // A colour picked in the app wins over Stud.IP's.
                before?.colorChosen == true -> e.copy(colorGroup = before.colorGroup, colorChosen = true)
                groups != null -> groups[e.id]?.let { e.copy(colorGroup = it) } ?: e
                else -> e.copy(colorGroup = before?.colorGroup)
            }
        }

        // The semester sync writes that semester's membership set; a course the
        // server lists for several semesters keeps every one of them.
        if (semesterId.isBlank()) {
            courseDao.replaceAllForOrg(orgId, colored)
        } else {
            courseDao.replaceAllForSemester(semesterId, orgId, colored)
        }
    }

    override suspend fun setCourseColor(courseId: String, orgId: String, group: Int) {
        require(group in 0..MAX_COLOR_GROUP) { "Stud.IP colour groups run from 0 to $MAX_COLOR_GROUP" }
        courseDao.setChosenColorGroup(courseId, orgId, group)
    }

    override suspend fun getCourseById(id: String, orgId: String): Course? =
        courseDao.getCourseById(id, orgId)?.toDomain()

    override suspend fun teachingCourseIds(orgId: String): Set<String> {
        val userId = jsonApiClient.currentUserId() ?: return emptySet()
        val teaching = mutableSetOf<String>()
        suspendCatching {
            jsonApiClient.paginate("/users/$userId/course-memberships") { res ->
                res.teachingCourseId()
            }.collect { ids -> teaching.addAll(ids.filterNotNull()) }
        }
        return teaching
    }

    override suspend fun enrolledCourseIds(orgId: String): Set<String>? {
        val userId = jsonApiClient.currentUserId() ?: return null
        val enrolled = mutableSetOf<String>()
        return suspendCatching {
            jsonApiClient.paginate("/users/$userId/course-memberships") { res ->
                res.membershipCourseId()
            }.collect { ids -> enrolled.addAll(ids.filterNotNull()) }
            enrolled.toSet()
        }.getOrNull()
    }

    override suspend fun courseLecturers(courseId: String): List<Lecturer> {
        // Teaching staff = dozent + tutor, fetched as two permission-filtered
        // queries (mirrors iOS): the unfiltered memberships list is not readable
        // for plain students, while the permission filter is. Names resolve via
        // the included user; the permission is carried for dozent/tutor grouping.
        val lecturers = listOf("dozent", "tutor").flatMap { permission ->
            suspendCatching { staff(courseId, permission) }.getOrDefault(emptyList())
        }
        return lecturers.distinctBy { it.userId ?: it.name }
            .sortedWith(compareBy({ if (it.permission == "dozent") 0 else 1 }, { it.name.lowercase() }))
    }

    override suspend fun courseLecturerNames(courseId: String): List<String>? =
        suspendCatching { staff(courseId, "dozent").map { it.name } }.getOrNull()

    private suspend fun staff(courseId: String, permission: String): List<Lecturer> {
        val (memberships, included) = jsonApiClient.fetchAllWithIncluded(
            "/courses/$courseId/memberships",
            extraParams = mapOf("include" to "user", "filter[permission]" to permission),
        )
        val users = included.filter { it.type == "users" }.associateBy { it.id }
        return memberships.mapNotNull { it.courseMemberInfo(users) }
            .filter { it.permission == permission }
            .map { Lecturer(userId = it.id, name = it.name, permission = it.permission) }
    }

    override suspend fun courseMembers(courseId: String): List<CourseMember> {
        val members = suspendCatching {
            // `?include=user` so we can resolve the real name + e-mail from the
            // included user resource (the membership `label` is usually blank).
            val (memberships, included) = jsonApiClient.fetchAllWithIncluded(
                "/courses/$courseId/memberships",
                extraParams = mapOf("include" to "user"),
            )
            val users = included.filter { it.type == "users" }.associateBy { it.id }
            memberships.mapNotNull { it.courseMemberInfo(users) }
        }.getOrDefault(emptyList())
        return members.distinctBy { it.id }
            .sortedWith(compareBy({ it.roleRank }, { it.name.lowercase() }))
    }
}

private const val MAX_COLOR_GROUP = 8
