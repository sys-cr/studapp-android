// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import de.studapp2.open.data.persistence.entity.CourseEntity
import de.studapp2.open.data.persistence.entity.CourseSemesterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {
    /** Courses of one semester, read through the course ↔ semester membership. */
    @Query(
        "SELECT courses.* FROM courses INNER JOIN course_semesters " +
            "ON course_semesters.courseId = courses.id AND course_semesters.orgId = courses.orgId " +
            "WHERE course_semesters.semesterId = :semesterId AND course_semesters.orgId = :orgId " +
            "ORDER BY courses.title ASC",
    )
    fun getCoursesBySemester(semesterId: String, orgId: String): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses WHERE orgId = :orgId AND isStudyGroup = 1 ORDER BY title ASC")
    fun getStudyGroupsForOrg(orgId: String): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses WHERE orgId = :orgId ORDER BY title ASC")
    fun getAllForOrg(orgId: String): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses WHERE id = :id AND orgId = :orgId LIMIT 1")
    suspend fun getCourseById(id: String, orgId: String): CourseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(courses: List<CourseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemberships(memberships: List<CourseSemesterEntity>)

    @Query("SELECT courseId FROM course_semesters WHERE semesterId = :semesterId AND orgId = :orgId")
    suspend fun courseIdsForSemester(semesterId: String, orgId: String): List<String>

    @Query("DELETE FROM course_semesters WHERE semesterId = :semesterId AND orgId = :orgId")
    suspend fun deleteMembershipsForSemester(semesterId: String, orgId: String)

    /** Drops those of [ids] that no semester lists any more. */
    @Query(
        "DELETE FROM courses WHERE orgId = :orgId AND id IN (:ids) " +
            "AND id NOT IN (SELECT courseId FROM course_semesters WHERE orgId = :orgId)",
    )
    suspend fun deleteUnlisted(orgId: String, ids: List<String>)

    /**
     * Atomic replace for the given semester slice – prevents stale enrolment leaks.
     * The semester's membership set is replaced as a whole; the courses are
     * upserted, so a course another semester also lists stays filed there too.
     * A course that dropped out of this semester is deleted only when no other
     * semester still lists it.
     */
    @Transaction
    suspend fun replaceAllForSemester(semesterId: String, orgId: String, fresh: List<CourseEntity>) {
        val previous = courseIdsForSemester(semesterId, orgId)
        deleteMembershipsForSemester(semesterId, orgId)
        insertAll(fresh)
        insertMemberships(fresh.map { CourseSemesterEntity(orgId = orgId, semesterId = semesterId, courseId = it.id) })
        val freshIds = fresh.mapTo(HashSet()) { it.id }
        val dropped = previous.filterNot { it in freshIds }
        if (dropped.isNotEmpty()) deleteUnlisted(orgId, dropped)
    }

    @Query("DELETE FROM courses WHERE orgId = :orgId")
    suspend fun deleteAllForOrg(orgId: String)

    @Query(
        "DELETE FROM course_semesters WHERE orgId = :orgId " +
            "AND courseId NOT IN (SELECT id FROM courses WHERE orgId = :orgId)",
    )
    suspend fun deleteOrphanedMemberships(orgId: String)

    /** Stores a colour group the user picked in the app; the sync keeps it. */
    @Query("UPDATE courses SET colorGroup = :group, colorChosen = 1 WHERE id = :id AND orgId = :orgId")
    suspend fun setChosenColorGroup(id: String, orgId: String, group: Int)

    /** Stores Stud.IP's colour group of a course unless the user picked one in the app. */
    @Query("UPDATE courses SET colorGroup = :group WHERE id = :id AND orgId = :orgId AND colorChosen = 0")
    suspend fun setServerColorGroup(id: String, orgId: String, group: Int)

    /** [setServerColorGroup] for several courses in one transaction. */
    @Transaction
    suspend fun setServerColorGroups(orgId: String, groups: Map<String, Int>) {
        groups.forEach { (id, group) -> setServerColorGroup(id, orgId, group) }
    }

    /**
     * Atomic replace of every course of the org, used when no semester is known.
     * The courses that stay keep the semesters they are filed in.
     */
    @Transaction
    suspend fun replaceAllForOrg(orgId: String, fresh: List<CourseEntity>) {
        deleteAllForOrg(orgId)
        insertAll(fresh)
        deleteOrphanedMemberships(orgId)
    }
}
