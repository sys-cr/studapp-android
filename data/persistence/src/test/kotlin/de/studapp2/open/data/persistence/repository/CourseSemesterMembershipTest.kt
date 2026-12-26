// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.data.persistence.dao.CourseDao
import de.studapp2.open.data.persistence.entity.CourseEntity
import de.studapp2.open.data.persistence.entity.CourseSemesterEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Locks down the per-semester course membership: a course listed for several
 * semesters (unlimited course, study group) stays filed under each of them, no
 * matter which semester was synced last. Runs the DAO's own replace logic on an
 * in-memory stand-in for the two tables.
 */
class CourseSemesterMembershipTest {

    /** In-memory `courses` + `course_semesters` behind the real [CourseDao] default methods. */
    private class InMemoryCourseDao : CourseDao {
        val courses = MutableStateFlow<Map<String, CourseEntity>>(emptyMap())
        val memberships = MutableStateFlow<Set<CourseSemesterEntity>>(emptySet())

        override fun getCoursesBySemester(semesterId: String, orgId: String): Flow<List<CourseEntity>> =
            memberships.map { set ->
                set.filter { it.semesterId == semesterId && it.orgId == orgId }
                    .mapNotNull { m -> courses.value[m.courseId]?.takeIf { it.orgId == orgId } }
                    .sortedBy { it.title }
            }

        override fun getStudyGroupsForOrg(orgId: String): Flow<List<CourseEntity>> = courses.map { all ->
            all.values.filter { it.orgId == orgId && it.isStudyGroup }.sortedBy { it.title }
        }

        override fun getAllForOrg(orgId: String): Flow<List<CourseEntity>> = courses.map { all ->
            all.values.filter { it.orgId == orgId }.sortedBy { it.title }
        }

        override suspend fun getCourseById(id: String, orgId: String) = courses.value[id]?.takeIf { it.orgId == orgId }

        override suspend fun insertAll(courses: List<CourseEntity>) {
            this.courses.value = this.courses.value + courses.associateBy { it.id }
        }

        override suspend fun insertMemberships(memberships: List<CourseSemesterEntity>) {
            this.memberships.value = this.memberships.value + memberships
        }

        override suspend fun courseIdsForSemester(semesterId: String, orgId: String) =
            memberships.value.filter { it.semesterId == semesterId && it.orgId == orgId }.map { it.courseId }

        override suspend fun deleteMembershipsForSemester(semesterId: String, orgId: String) {
            memberships.value = memberships.value.filterNot { it.semesterId == semesterId && it.orgId == orgId }.toSet()
        }

        override suspend fun deleteUnlisted(orgId: String, ids: List<String>) {
            val listed = memberships.value.filter { it.orgId == orgId }.map { it.courseId }.toSet()
            courses.value = courses.value.filterNot { (id, c) -> c.orgId == orgId && id in ids && id !in listed }
        }

        override suspend fun deleteAllForOrg(orgId: String) {
            courses.value = courses.value.filterNot { it.value.orgId == orgId }
        }

        override suspend fun deleteOrphanedMemberships(orgId: String) {
            memberships.value =
                memberships.value.filterNot { it.orgId == orgId && it.courseId !in courses.value }.toSet()
        }

        override suspend fun setChosenColorGroup(id: String, orgId: String, group: Int) {
            val course = courses.value[id]?.takeIf { it.orgId == orgId } ?: return
            courses.value = courses.value + (id to course.copy(colorGroup = group, colorChosen = true))
        }

        override suspend fun setServerColorGroup(id: String, orgId: String, group: Int) {
            val course = courses.value[id]?.takeIf { it.orgId == orgId && !it.colorChosen } ?: return
            courses.value = courses.value + (id to course.copy(colorGroup = group))
        }
    }

    private fun course(id: String, semesterId: String, isStudyGroup: Boolean = false) = CourseEntity(
        id = id, number = null, title = id, subtitle = null, description = null, courseType = null,
        location = null, semesterId = semesterId, orgId = ORG, colorGroup = null, isStudyGroup = isStudyGroup,
    )

    private suspend fun InMemoryCourseDao.idsFor(semesterId: String) =
        getCoursesBySemester(semesterId, ORG).first().map {
            it.id
        }

    @Test
    fun `course listed for two semesters stays in the current one after browsing an older one`() = runTest {
        val dao = InMemoryCourseDao()
        dao.replaceAllForSemester(CURRENT, ORG, listOf(course("lecture", CURRENT), course("unlimited", CURRENT)))
        // Browsing an older semester re-lists the unlimited course with that semester.
        dao.replaceAllForSemester(OLD, ORG, listOf(course("old", OLD), course("unlimited", OLD)))

        assertEquals(listOf("lecture", "unlimited"), dao.idsFor(CURRENT))
        assertEquals(listOf("old", "unlimited"), dao.idsFor(OLD))
    }

    @Test
    fun `study group keeps its flag and membership across semester syncs`() = runTest {
        val dao = InMemoryCourseDao()
        dao.replaceAllForSemester(CURRENT, ORG, listOf(course("group", CURRENT, isStudyGroup = true)))
        dao.replaceAllForSemester(OLD, ORG, listOf(course("group", OLD, isStudyGroup = true)))

        assertEquals(listOf("group"), dao.idsFor(CURRENT))
        assertEquals(listOf("group"), dao.getStudyGroupsForOrg(ORG).first().map { it.id })
    }

    @Test
    fun `a re-sync replaces only that semester's membership and drops unlisted courses`() = runTest {
        val dao = InMemoryCourseDao()
        dao.replaceAllForSemester(CURRENT, ORG, listOf(course("a", CURRENT), course("shared", CURRENT)))
        dao.replaceAllForSemester(OLD, ORG, listOf(course("shared", OLD)))

        // "a" and "shared" left the current semester; "shared" is still listed for OLD.
        dao.replaceAllForSemester(CURRENT, ORG, listOf(course("b", CURRENT)))

        assertEquals(listOf("b"), dao.idsFor(CURRENT))
        assertEquals(listOf("shared"), dao.idsFor(OLD))
        assertNull(dao.getCourseById("a", ORG), "a course no semester lists any more is removed")
        assertTrue(dao.getCourseById("shared", ORG) != null)
    }

    @Test
    fun `org-wide replace leaves the courses that stay in their semesters`() = runTest {
        val dao = InMemoryCourseDao()
        dao.replaceAllForSemester(CURRENT, ORG, listOf(course("a", CURRENT), course("left", CURRENT)))
        dao.replaceAllForOrg(ORG, listOf(course("a", CURRENT), course("b", CURRENT)))

        assertEquals(listOf("a"), dao.idsFor(CURRENT))
        assertEquals(listOf(CURRENT), dao.memberships.value.map { it.semesterId })
        assertEquals(listOf("a", "b"), dao.getAllForOrg(ORG).first().map { it.id })
    }

    private companion object {
        const val ORG = "org"
        const val CURRENT = "ws25"
        const val OLD = "ss25"
    }
}
