// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.CourseMember
import de.studapp2.open.core.domain.Lecturer
import kotlinx.coroutines.flow.Flow

/** Cached access to the user's courses plus course membership reads. */
interface CourseRepository {
    /**
     * Observes the cached courses of one semester, read through the per-semester
     * membership the semester sync wrote (a course listed for several semesters,
     * e.g. an unlimited course or a study group, belongs to each of them).
     */
    fun getCoursesForSemester(semesterId: String, orgId: String): Flow<List<Course>>

    /** Observes every cached study group of the organization, independent of semesters. */
    fun getStudyGroups(orgId: String): Flow<List<Course>>

    /** Observes all cached courses of the organization. */
    fun getAllCourses(orgId: String): Flow<List<Course>>

    /** Fetches the user's courses of one semester from the server into the cache; throws when that fails. */
    suspend fun syncCoursesForSemester(semesterId: String, orgId: String)

    /** Returns the cached course with [id], or null when unknown. */
    suspend fun getCourseById(id: String, orgId: String): Course?

    /**
     * Gives the course the Stud.IP colour group [group] (0–8) on this device.
     * The choice is not written to Stud.IP – the tone follows the colour scheme
     * anyway – and later syncs keep it.
     */
    suspend fun setCourseColor(courseId: String, orgId: String, group: Int)

    /**
     * Course ids where the user has a teaching role (`permission ∈ {dozent, tutor}`),
     * read from `/users/{id}/course-memberships`. Drives the lecturer quick-access .
     */
    suspend fun teachingCourseIds(orgId: String): Set<String>

    /** Lecturers of a course with linked user ids (`/courses/{id}/memberships?filter[permission]=dozent`). */
    suspend fun courseLecturers(courseId: String): List<Lecturer>

    /**
     * Names of the course's lecturers without its tutors, in one request.
     * `null` when they could not be read, so a caller can ask again.
     */
    suspend fun courseLecturerNames(courseId: String): List<String>?

    /**
     * Full participant roster of a course (`/courses/{id}/memberships`, all
     * permissions), sorted teachers-first then by name. Lecturer read.
     */
    suspend fun courseMembers(courseId: String): List<CourseMember>

    /**
     * Every course id the person is a member of, read from
     * `/users/{id}/course-memberships` – one request, whatever the role.
     *
     * The answer to the only question Stud.IP's JSON:API settles about an
     * enrolment: whether the person is in by now. `null` when the memberships
     * could not be read, so a failed read never looks like "no memberships".
     */
    suspend fun enrolledCourseIds(orgId: String): Set<String>?
}
