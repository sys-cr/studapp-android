// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Message
import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.core.domain.Semester

/** Fixed sample data for the snapshot tests; timestamps are absolute so renders stay stable. */
internal object SnapshotFixtures {
    const val ORG = "org-1"
    const val START = 1_789_000_000L

    val semester = Semester(
        id = "sem-1",
        title = "Summer term 2026",
        token = "SoSe26",
        begin = 1_775_000_000L,
        end = 1_790_000_000L,
        isCurrent = true,
        visible = true,
        orgId = ORG,
    )

    val courses = listOf(
        course("c1", "Algorithms and Data Structures", "Lecture", colorGroup = 0),
        course("c2", "Linear Algebra", "Exercise", colorGroup = 2),
        course("c3", "Software Engineering", null, colorGroup = 5),
    )

    val events = listOf(
        event("e1", "Algorithms and Data Structures", START, "Room 101"),
        event("e2", "Linear Algebra", START + 7_200L, null, cancelled = true),
        event("e3", "Software Engineering", START + 86_400L, "Lecture hall A"),
    )

    val slots = listOf(
        ScheduleSlot(
            id = "s1",
            orgId = ORG,
            title = "Algorithms and Data Structures",
            weekday = 1,
            startMinutes = 10 * 60,
            endMinutes = 12 * 60,
            location = "Room 101",
            courseId = "c1",
        ),
    )

    /** A weekly template: two course dates and one personal entry. */
    val timetableSlots = slots + listOf(
        ScheduleSlot(
            id = "s2",
            orgId = ORG,
            title = "Linear Algebra",
            weekday = 3,
            startMinutes = 14 * 60,
            endMinutes = 16 * 60,
            location = "Lecture hall A",
            courseId = "c2",
        ),
        ScheduleSlot(
            id = "p1",
            orgId = ORG,
            title = "Study group",
            weekday = 4,
            startMinutes = 9 * 60,
            endMinutes = 10 * 60 + 30,
            location = null,
        ),
    )

    val files = listOf(
        file("f1", "Lecture 01.pdf", "application/pdf", downloadable = true),
        file("f2", "Exercise sheet.docx", null, downloadable = false),
    )

    val messages = listOf(
        message("m1", "Room change for Tuesday", "Course office", isRead = false),
        message("m2", "Exam registration open", "Examination office", isRead = false),
        message("m3", "Slides uploaded", null, isRead = true),
    )

    val announcement = Announcement(
        id = "a1",
        title = "Library opening hours",
        content = "",
        mkdate = START,
        expire = null,
        authorId = null,
        courseId = null,
        orgId = ORG,
    )

    /** Home: the next session in half an hour, a cancelled one after it, one tomorrow. */
    val homeEvents = listOf(
        event("h1", "Algorithms and Data Structures", START + 5 * 3_600L + 1_800L, "Room 101", course = "c1"),
        event("h2", "Linear Algebra", START + 8 * 3_600L, "Lecture hall A", course = "c2", cancelled = true),
        event("h3", "Software Engineering", START + 29 * 3_600L, null, course = "c3"),
    )

    private fun course(id: String, title: String, subtitle: String?, colorGroup: Int? = null) = Course(
        id = id,
        number = null,
        title = title,
        subtitle = subtitle,
        description = null,
        courseType = null,
        location = null,
        semesterId = semester.id,
        orgId = ORG,
        colorGroup = colorGroup,
    )

    @Suppress("LongParameterList") // Fixture builder: named defaults read better than a spec object.
    private fun event(
        id: String,
        title: String,
        start: Long,
        location: String?,
        course: String? = null,
        cancelled: Boolean = false,
    ) = Event(
        id = id,
        title = title,
        description = null,
        start = start,
        end = start + 5_400L,
        location = location,
        courseId = course ?: "c-$id",
        eventType = null,
        orgId = ORG,
        isCancelled = cancelled,
    )

    private fun file(id: String, name: String, mimeType: String?, downloadable: Boolean) = FileRef(
        id = id,
        name = name,
        description = null,
        mimeType = mimeType,
        size = 245_000L,
        mkdate = START,
        chdate = START,
        folderId = "folder-1",
        courseId = "c1",
        downloadUrl = null,
        isDownloadable = downloadable,
        orgId = ORG,
    )

    private fun message(id: String, subject: String, sender: String?, isRead: Boolean) = Message(
        id = id,
        orgId = ORG,
        subject = subject,
        body = "",
        senderId = null,
        senderName = sender,
        isRead = isRead,
        mkdate = START,
    )
}
