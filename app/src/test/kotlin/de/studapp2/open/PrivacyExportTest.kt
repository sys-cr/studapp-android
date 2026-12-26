// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.AccessibilityMode
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.CourseCardSetting
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Folder
import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.HomeWidgetSetting
import de.studapp2.open.core.domain.Message
import de.studapp2.open.core.domain.PendingEnrolment
import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.domain.ThemePreference
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.domain.blubber.BlubberChatPerson
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberOutboxState
import de.studapp2.open.core.domain.blubber.BlubberPrivateChatDraft
import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.domain.forum.ForumPosting
import de.studapp2.open.core.domain.forum.ForumReaction
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.ListWindow
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The data export left out much of what the device stores –
 * announcement bodies, event and course descriptions, file and folder entries,
 * the timetable, the user's own unsent chat messages (Art. 20), pins, the
 * canteen, the widget layout and the session record.
 */
class PrivacyExportTest {

    private val repositories = LocalDataRepositories(
        courseRepository = mockk(relaxed = true) {
            every { getAllCourses(ORG) } returns flowOf(listOf(course()))
        },
        announcementRepository = mockk(relaxed = true) {
            coEvery { allStored(ORG) } returns listOf(announcement())
        },
        eventRepository = mockk(relaxed = true) {
            every { getEventsInRange(0, Long.MAX_VALUE, ORG) } returns flowOf(listOf(event()))
        },
        messageRepository = mockk(relaxed = true) {
            every { getInbox(ORG, ListWindow.ALL) } returns flowOf(listOf(message()))
        },
        userRepository = mockk(relaxed = true) {
            coEvery { fetchProfile(ORG, any()) } returns UserProfile(
                id = "u1",
                username = "kbeispiel",
                fullName = "Kim Beispiel",
                firstName = "Kim",
                lastName = "Beispiel",
                email = null,
                avatarUrl = "https://uni.example/a.png",
                roles = setOf("autor"),
                orgId = ORG,
            )
        },
        fileRepository = mockk(relaxed = true) {
            coEvery { allFolders(ORG) } returns listOf(folder())
            coEvery { allFiles(ORG) } returns listOf(file())
        },
        blubberThreadRepository = mockk(relaxed = true),
        blubberCommentRepository = mockk(relaxed = true),
        blubberOutboxRepository = mockk(relaxed = true) {
            coEvery { all(ORG) } returns listOf(unsent())
        },
        blubberDraftRepository = mockk(relaxed = true) {
            coEvery { load(ORG) } returns BlubberPrivateChatDraft(
                participants = listOf(BlubberChatPerson("u2", "Lena Testfeld")),
                message = "Treffen wir uns?",
            )
        },
        forumDiscussionRepository = mockk(relaxed = true) {
            coEvery { all(ORG) } returns listOf(thread())
        },
        forumPostingRepository = mockk(relaxed = true) {
            coEvery { ofDiscussion("d1", ORG) } returns listOf(
                posting("p1").copy(reactions = listOf(ForumReaction("r1", "👍", "u2"))),
                posting("p2").copy(isAnonymous = true, authorId = null, authorName = null),
            )
        },
        scheduleRepository = mockk(relaxed = true) {
            coEvery { allSlots(ORG) } returns listOf(
                ScheduleSlot(
                    id = "s1",
                    orgId = ORG,
                    title = "Analysis I",
                    weekday = 2,
                    startMinutes = 8 * 60 + 15,
                    endMinutes = 9 * 60 + 45,
                    location = "HS 1",
                ),
            )
        },
        hiddenAuthorRepository = mockk(relaxed = true) {
            coEvery { all(ORG) } returns listOf(HiddenAuthor(ORG, "u-x", "Person X", 0))
        },
        sessionRepository = mockk(relaxed = true) {
            coEvery { currentSession() } returns SessionState(
                orgId = ORG,
                loggedInAt = 100,
                lastForegroundAt = 200,
                jsonApiBaseUrl = "https://uni.example/jsonapi.php/v1",
                orgDisplayName = "Uni",
            )
        },
    )

    private val preferences = mockk<AppPreferences>(relaxed = true) {
        every { theme } returns flowOf(ThemePreference.System)
        every { followStudIpLanguage } returns flowOf(false)
        every { studIpLanguage } returns flowOf("en")
        every { backgroundSyncEnabled } returns flowOf(true)
        every { notificationsEnabled } returns flowOf(false)
        every { accessibilityMode } returns flowOf(AccessibilityMode.Standard)
        every { pinnedCourseIds } returns flowOf(listOf("c1"))
        every { homeWidgets } returns flowOf(listOf(HomeWidgetSetting("mensa", visible = false)))
        every { defaultCourseCards } returns flowOf(emptyList())
        every { courseCards("c1") } returns flowOf(
            listOf(CourseCardSetting("files", visible = true), CourseCardSetting("news", visible = false)),
        )
        every { lastActivityPoll } returns flowOf(100L)
        every { favoriteMensaId(ORG) } returns flowOf(42)
        every { colorSchemeId } returns flowOf("forest")
        every { sessionRemindersEnabled } returns flowOf(true)
        every { sessionReminderLeadMinutes } returns flowOf(30)
        every { pendingEnrolments(ORG) } returns flowOf(
            listOf(PendingEnrolment("c9", "Warteliste Statistik", startedAt = 100, lastCheckedAt = 200)),
        )
    }

    @Test
    fun `the export carries every stored category`() = runTest {
        val json = Json.parseToJsonElement(
            PrivacyViewModel(ORG, repositories, preferences, mockk(relaxed = true)).buildExportJson(),
        ).jsonObject

        assertEquals("Der volle Text", json.first("announcements")["content"]?.jsonPrimitive?.content)
        assertEquals("false", json.first("announcements")["read"]?.jsonPrimitive?.content)
        assertEquals("u1", json.obj("profile")["id"]?.jsonPrimitive?.content)
        assertEquals("autor", json.obj("profile")["roles"]?.jsonArray?.single()?.jsonPrimitive?.content)
        assertEquals("https://uni.example/a.png", json.obj("profile")["avatarUrl"]?.jsonPrimitive?.content)
        assertEquals("Raum und Ablauf", json.first("events")["description"]?.jsonPrimitive?.content)
        assertEquals("Worum es geht", json.first("courses")["description"]?.jsonPrimitive?.content)
        assertEquals("Skripte", json.first("folders")["title"]?.jsonPrimitive?.content)
        assertEquals("Skript.pdf", json.first("files")["title"]?.jsonPrimitive?.content)
        assertEquals("tuesday 08:15–09:45", json.first("schedule")["detail"]?.jsonPrimitive?.content)
        assertEquals("HS 1", json.first("schedule")["location"]?.jsonPrimitive?.content)
        assertEquals("1970-01-01T00:01:40Z", json.first("messages")["receivedAt"]?.jsonPrimitive?.content)
        assertEquals("true", json.first("messages")["read"]?.jsonPrimitive?.content)
        assertEquals("Mein eigener Text", json.first("unsentChatMessages")["title"]?.jsonPrimitive?.content)
        val draft = json.obj("chatDraft")
        assertEquals("Treffen wir uns?", draft["text"]?.jsonPrimitive?.content)
        assertEquals("Lena Testfeld", draft.first("people")["title"]?.jsonPrimitive?.content)
        assertTrue(json.getValue("notIncluded").jsonArray.none { "search index" in it.jsonPrimitive.content })
        assertEquals("Person X", json.first("hiddenPeople")["title"]?.jsonPrimitive?.content)
        assertEquals("https://uni.example/jsonapi.php/v1", json.obj("session")["apiUrl"]?.jsonPrimitive?.content)
        val enrolment = json.first("pendingEnrolments")
        assertEquals("Warteliste Statistik", enrolment["title"]?.jsonPrimitive?.content)
        assertEquals("c9", enrolment["id"]?.jsonPrimitive?.content)
        assertEquals("1970-01-01T00:01:40Z", enrolment["detail"]?.jsonPrimitive?.content)
        assertEquals("1970-01-01T00:03:20Z", enrolment["lastCheckedAt"]?.jsonPrimitive?.content)
        val settings = json.obj("settings")
        assertEquals("c1", settings["pinnedCourseIds"]?.jsonArray?.single()?.jsonPrimitive?.content)
        assertEquals("mensa:hidden", settings["homeWidgets"]?.jsonArray?.single()?.jsonPrimitive?.content)
        assertEquals(
            "c1 (files:shown, news:hidden)",
            settings["courseCards"]?.jsonArray?.single()?.jsonPrimitive?.content,
        )
        assertEquals("1970-01-01T00:01:40Z", settings["lastNewsCheckAt"]?.jsonPrimitive?.content)
        assertEquals("42", settings["favoriteCanteenId"]?.jsonPrimitive?.content)
        assertEquals("forest", settings["colorScheme"]?.jsonPrimitive?.content)
        assertNull(settings["deviceSearchEnabled"], "a removed setting is not exported")
        assertEquals("30", settings["sessionReminderLeadMinutes"]?.jsonPrimitive?.content)
    }

    @Test
    fun `the export lists the stored forum without naming anonymous authors`() = runTest {
        val json = Json.parseToJsonElement(
            PrivacyViewModel(ORG, repositories, preferences, mockk(relaxed = true)).buildExportJson(),
        ).jsonObject

        val thread = json.first("forum")
        assertEquals("Frage zu Blatt 3", thread["title"]?.jsonPrimitive?.content)
        assertEquals("c1", thread["courseId"]?.jsonPrimitive?.content)
        assertEquals("Kim Beispiel", thread["author"]?.jsonPrimitive?.content)
        assertNull(thread["authorId"])
        assertEquals("true", thread["postedIn"]?.jsonPrimitive?.content)
        assertNull(thread["subscribed"])
        val (named, anonymous) = thread.getValue("postings").jsonArray.map { it.jsonObject }
        assertEquals("Kim Beispiel", named["author"]?.jsonPrimitive?.content)
        assertEquals("Mein Beitrag", named["text"]?.jsonPrimitive?.content)
        assertEquals("👍", named.first("reactions")["emoji"]?.jsonPrimitive?.content)
        assertEquals("true", named["own"]?.jsonPrimitive?.content)
        assertNull(anonymous["own"])
        assertEquals("", anonymous["author"]?.jsonPrimitive?.content)
        assertEquals("true", anonymous["anonymous"]?.jsonPrimitive?.content)
    }

    private fun thread() = ForumDiscussion(
        id = "d1",
        orgId = ORG,
        courseId = "c1",
        title = "Frage zu Blatt 3",
        isSticky = false,
        isClosed = false,
        authorId = "u1",
        authorName = "Kim Beispiel",
        typeName = null,
        postingsCount = 2,
        unreadCount = 0,
        recentActivity = null,
        mkdate = 0,
        chdate = 0,
        isMine = true,
    )

    private fun posting(id: String) = ForumPosting(
        id = id,
        orgId = ORG,
        discussionId = "d1",
        parentId = null,
        bodyHtml = "<p>Mein Beitrag</p>",
        bodyPlain = "Mein Beitrag",
        isAnonymous = false,
        authorId = "u1",
        authorName = "Kim Beispiel",
        reactions = emptyList(),
        mkdate = 0,
        chdate = 0,
    )

    private fun JsonObject.first(key: String): JsonObject = getValue(key).jsonArray.first().jsonObject

    private fun JsonObject.obj(key: String): JsonObject = getValue(key).jsonObject

    private fun course() = Course(
        id = "c1",
        number = null,
        title = "Analysis I",
        subtitle = null,
        description = "Worum es geht",
        courseType = null,
        location = null,
        semesterId = null,
        orgId = ORG,
    )

    private fun announcement() = Announcement(
        id = "a1",
        title = "Klausur",
        content = "Der volle Text",
        mkdate = 0,
        expire = null,
        authorId = null,
        courseId = "c1",
        orgId = ORG,
    )

    private fun event() = Event(
        id = "e1",
        title = "Vorlesung",
        description = "Raum und Ablauf",
        start = 0,
        end = 60,
        location = "HS 1",
        courseId = "c1",
        eventType = null,
        orgId = ORG,
    )

    private fun folder() = Folder(
        id = "f1",
        name = "Skripte",
        description = null,
        folderId = null,
        courseId = "c1",
        mkdate = 0,
        chdate = 0,
        orgId = ORG,
    )

    private fun file() = FileRef(
        id = "d1",
        name = "Skript.pdf",
        description = null,
        mimeType = "application/pdf",
        size = 1024,
        mkdate = 0,
        chdate = 0,
        folderId = "f1",
        courseId = "c1",
        downloadUrl = null,
        orgId = ORG,
    )

    private fun message() = Message(
        id = "m1",
        orgId = ORG,
        subject = "Sprechstunde",
        body = "",
        senderId = "u1",
        senderName = "Prof. X",
        isRead = true,
        mkdate = 100,
    )

    private fun unsent() = BlubberOutboxItem(
        id = "o1",
        orgId = ORG,
        threadId = "t1",
        authorId = "me",
        content = "Mein eigener Text",
        createdAt = 0,
        state = BlubberOutboxState.Failed(422),
    )

    private companion object {
        const val ORG = "org"
    }
}
