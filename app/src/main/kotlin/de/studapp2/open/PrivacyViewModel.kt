// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.lifecycle.ViewModel
import de.studapp2.open.core.domain.AccessibilityMode
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Folder
import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.Message
import de.studapp2.open.core.domain.PendingEnrolment
import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberPrivateChatDraft
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.domain.forum.ForumPosting
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.ListWindow
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.DayOfWeek
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * GDPR (DSGVO Art. 15/17) operations as an app function: export all locally-held
 * data as JSON, and erase all local data (cache + tokens + session). Mirrors the
 * iOS "Daten-Export" + "Alle lokalen Daten löschen" Settings actions.
 */
class PrivacyViewModel(
    private val orgId: String,
    private val repositories: LocalDataRepositories,
    private val preferences: AppPreferences,
    private val teardown: TeardownRunner,
) : ViewModel() {

    /** Builds a human-readable JSON snapshot of everything stored locally for this org. */
    suspend fun buildExportJson(): String {
        // Offline the export still names the person: the profile stored on the device.
        val profile = suspendCatching { repositories.userRepository.fetchProfile(orgId) }.getOrNull()
            ?: suspendCatching { repositories.userRepository.storedProfile(orgId) }.getOrNull()
        val courses = suspendCatching { repositories.courseRepository.getAllCourses(orgId).first() }
            .getOrDefault(emptyList())
        val announcements = suspendCatching {
            repositories.announcementRepository.allStored(orgId)
        }.getOrDefault(emptyList())
        val events = suspendCatching { repositories.eventRepository.getEventsInRange(0, Long.MAX_VALUE, orgId).first() }
            .getOrDefault(emptyList())
        val messages = suspendCatching { repositories.messageRepository.getInbox(orgId, ListWindow.ALL).first() }
            .getOrDefault(emptyList())
        val channels = suspendCatching { repositories.blubberThreadRepository.all(orgId) }
            .getOrDefault(emptyList())
        // Which files were opened and when is a trail this device creates by
        // being used; the files themselves are the university's, the trail is not.
        val openedFiles = suspendCatching { repositories.fileRepository.openedFileTrail(orgId) }
            .getOrDefault(emptyList())
        val stored = StoredExtras(
            folders = suspendCatching { repositories.fileRepository.allFolders(orgId) }.getOrDefault(emptyList()),
            files = suspendCatching { repositories.fileRepository.allFiles(orgId) }.getOrDefault(emptyList()),
            slots = suspendCatching { repositories.scheduleRepository.allSlots(orgId) }.getOrDefault(emptyList()),
            outbox = suspendCatching { repositories.blubberOutboxRepository.all(orgId) }.getOrDefault(emptyList()),
            chatDraft = suspendCatching { repositories.blubberDraftRepository.load(orgId) }.getOrNull(),
            hidden = suspendCatching { repositories.hiddenAuthorRepository.all(orgId) }.getOrDefault(emptyList()),
            session = suspendCatching { repositories.sessionRepository.currentSession() }.getOrNull(),
        )

        val pendingEnrolments = preferences.pendingEnrolments(orgId).first()

        val root = buildJsonObject {
            put("export", "Local data export")
            put("organization", orgId)
            if (profile != null) {
                put(
                    "profile",
                    buildJsonObject {
                        put("id", profile.id)
                        put("username", profile.username)
                        put("fullName", profile.fullName)
                        put("email", profile.email ?: "")
                        profile.avatarUrl?.let { put("avatarUrl", it) }
                        putJsonArray("roles") { profile.roles.forEach { add(it) } }
                    },
                )
            }
            putCourseContent(courses, announcements, events)
            putPendingEnrolments(pendingEnrolments)
            putMessages(messages)
            putJsonArray("openedFiles") {
                openedFiles.forEach {
                    add(strObj(it.fileId, it.name, "${formatStamp(it.openedAt)} · ${it.mimeType ?: ""}"))
                }
            }
            putStoredExtras(stored)
            put("chats", buildChats(channels))
            put("forum", buildForum(profile?.id))
            put("settings", buildAppSettings(courses))
            putNotIncluded()
        }
        return prettyJson.encodeToString(JsonElement.serializer(), root)
    }

    /**
     * The chat channels held locally, each with the window of messages that is
     * actually stored on the device. The read marker is client-only, so it only
     * exists here and belongs in the snapshot.
     */
    private suspend fun buildChats(channels: List<BlubberThread>) = buildJsonArray {
        channels.forEach { channel ->
            val stored = suspendCatching { repositories.blubberCommentRepository.all(channel.id, orgId) }
                .getOrDefault(emptyList())
            add(
                buildJsonObject {
                    put("id", channel.id)
                    put("name", channel.name)
                    put("kind", channel.contextType.wireValue)
                    put("readUpTo", channel.localVisitedAt ?: 0L)
                    putJsonArray("messages") {
                        stored.forEach { message ->
                            add(
                                buildJsonObject {
                                    put("id", message.id)
                                    put("author", message.authorName ?: "")
                                    put("createdAt", message.mkdate)
                                    put("text", message.bodyPlain)
                                },
                            )
                        }
                    }
                },
            )
        }
    }

    /**
     * The forum threads held locally, each with the postings stored for it and
     * their reactions. An anonymous posting is marked so and names nobody, and a
     * thread names who started it only if that posting is not anonymous.
     */
    private suspend fun buildForum(ownId: String?) = buildJsonArray {
        val threads = suspendCatching { repositories.forumDiscussionRepository.all(orgId) }.getOrDefault(emptyList())
        threads.forEach { thread ->
            val postings = suspendCatching { repositories.forumPostingRepository.ofDiscussion(thread.id, orgId) }
                .getOrDefault(emptyList())
            add(
                buildJsonObject {
                    put("id", thread.id)
                    put("title", thread.title)
                    put("courseId", thread.courseId)
                    thread.authorName?.let { put("author", it) }
                    if (thread.isMine) put("postedIn", true)
                    if (thread.isSubscribed) put("subscribed", true)
                    put("createdAt", formatStamp(thread.mkdate))
                    putJsonArray("postings") { postings.forEach { add(forumPosting(it, ownId)) } }
                },
            )
        }
    }

    private fun forumPosting(posting: ForumPosting, ownId: String?) = buildJsonObject {
        put("id", posting.id)
        put("author", posting.authorName.orEmpty())
        if (posting.isAnonymous) put("anonymous", true)
        if (ownId != null && posting.authorId == ownId) put("own", true)
        put("createdAt", formatStamp(posting.mkdate))
        put("text", posting.bodyPlain)
        if (posting.reactions.isNotEmpty()) {
            putJsonArray("reactions") {
                posting.reactions.forEach { reaction ->
                    add(
                        buildJsonObject {
                            put("emoji", reaction.emoji)
                            reaction.userId?.let { put("userId", it) }
                        },
                    )
                }
            }
        }
    }

    /** Courses, announcements and events, each with the texts the device stores for them. */
    private fun JsonObjectBuilder.putCourseContent(
        courses: List<Course>,
        announcements: List<Announcement>,
        events: List<Event>,
    ) {
        putJsonArray("courses") {
            courses.forEach { add(strObj(it.id, it.displayTitle, it.subtitle, "description" to it.description)) }
        }
        putJsonArray("announcements") {
            announcements.forEach {
                add(
                    strObj(
                        it.id,
                        it.title,
                        formatStamp(it.mkdate),
                        "content" to it.content,
                        "courseId" to it.courseId,
                        "read" to it.isRead.toString(),
                    ),
                )
            }
        }
        putJsonArray("events") {
            events.forEach {
                add(
                    strObj(
                        it.id,
                        it.title ?: "",
                        it.location,
                        "start" to formatStamp(it.start),
                        "end" to formatStamp(it.end),
                        "description" to it.description,
                    ),
                )
            }
        }
    }

    /** Inbox entries as stored: subject, sender, date and read state – the bodies are never kept. */
    private fun JsonObjectBuilder.putMessages(messages: List<Message>) {
        putJsonArray("messages") {
            messages.forEach {
                add(
                    strObj(
                        it.id,
                        it.subject,
                        it.senderName,
                        "receivedAt" to formatStamp(it.mkdate),
                        "read" to it.isRead.toString(),
                    ),
                )
            }
        }
    }

    /**
     * Which courses this device is waiting for a place in. The enrolment itself
     * happened on the website; the watching is this device's own trail.
     */
    private fun JsonObjectBuilder.putPendingEnrolments(enrolments: List<PendingEnrolment>) {
        putJsonArray("pendingEnrolments") {
            enrolments.forEach {
                add(
                    strObj(
                        it.courseId,
                        it.courseTitle,
                        formatStamp(it.startedAt),
                        "lastCheckedAt" to it.lastCheckedAt?.let(::formatStamp),
                    ),
                )
            }
        }
    }

    private fun JsonObjectBuilder.putNotIncluded() {
        // What is deliberately NOT in the export, so the reader knows the
        // snapshot is complete for what is stored (Art. 15 transparency).
        putJsonArray("notIncluded") {
            add("Message bodies are never stored on the device (fetched live, then discarded).")
            add(
                "Opened files stay in the app's cache until sign-out; their contents are not copied " +
                    "into this export.",
            )
            add("Chat messages outside the stored window stay on Stud.IP and are not part of this snapshot.")
            add("Forum postings of discussions you have not opened stay on Stud.IP and are not part of this snapshot.")
            add("Authentication tokens live only in the encrypted keystore and are excluded by design.")
            add(
                "The key of a calendar subscription, if one was set up, is kept encrypted like the tokens " +
                    "and is excluded for the same reason.",
            )
            add(
                "Files saved to the device's Download folder belong to you, not to the app; they are " +
                    "neither listed here nor removed at sign-out.",
            )
            add("File contents are not duplicated here; only the fact that a file was opened, and when.")
            add(
                "Chat pictures shown in the app are kept in an image cache until sign-out; they are " +
                    "the pictures of the chats listed above and are not copied into this export.",
            )
            add(
                "Photographed pages and the PDF made from them, earlier exports and calendar files wait " +
                    "in the app's cache until sign-out; they are your own copies and are not repeated here.",
            )
            add(
                "Technical records without a content of their own: when which list was last refreshed, the " +
                    "public details of your university, the version of its notice you confirmed, and the key " +
                    "by which your university recognises the app on this device.",
            )
        }
    }

    /** Folders, file entries, timetable, unsent chat texts, hidden people and the session. */
    private fun JsonObjectBuilder.putStoredExtras(stored: StoredExtras) {
        putJsonArray("folders") {
            stored.folders.forEach {
                add(strObj(it.id, it.name, it.description, "courseId" to it.courseId, "parentId" to it.folderId))
            }
        }
        putJsonArray("files") {
            stored.files.forEach {
                add(
                    strObj(
                        it.id,
                        it.name,
                        "${it.mimeType ?: ""} · ${it.size} B · ${formatStamp(it.chdate)}",
                        "description" to it.description,
                        "courseId" to it.courseId,
                        "folderId" to it.folderId,
                    ),
                )
            }
        }
        putJsonArray("schedule") {
            stored.slots.forEach {
                val time = "${weekdayName(it.weekday)} ${hhmm(it.startMinutes)}–${hhmm(it.endMinutes)}"
                add(strObj(it.id, it.title, time, "location" to it.location))
            }
        }
        // Art. 20: what the user wrote and the app still holds for delivery.
        putJsonArray("unsentChatMessages") {
            stored.outbox.forEach {
                add(
                    strObj(
                        it.id,
                        it.content,
                        "${formatStamp(it.createdAt)} · ${it.state::class.simpleName}",
                        "channel" to it.threadId,
                    ),
                )
            }
        }
        stored.chatDraft?.let { put("chatDraft", buildChatDraft(it)) }
        putJsonArray("hiddenPeople") {
            stored.hidden.forEach { add(strObj(it.authorId, it.name, formatStamp(it.hiddenAt))) }
        }
        stored.session?.let { put("session", buildSession(it)) }
    }

    private fun buildSession(session: SessionState) = buildJsonObject {
        put("organization", session.orgId)
        put("organizationName", session.orgDisplayName)
        put("apiUrl", session.jsonApiBaseUrl)
        put("signedInAt", formatStamp(session.loggedInAt))
        put("lastForegroundAt", formatStamp(session.lastForegroundAt))
    }

    /** The unfinished new chat: its text and the people it is meant for. */
    private fun buildChatDraft(draft: BlubberPrivateChatDraft) = buildJsonObject {
        put("text", draft.message)
        putJsonArray("people") { draft.participants.forEach { add(strObj(it.id, it.fullName, null)) } }
        draft.threadId?.let { put("channel", it) }
    }

    /** The locally-held app settings (Art. 15: they are personal configuration data too). */
    private suspend fun buildAppSettings(courses: List<Course>) = buildJsonObject {
        put("pinnedCourseIds", buildJsonArray { preferences.pinnedCourseIds.first().forEach { add(it) } })
        put(
            "homeWidgets",
            buildJsonArray { preferences.homeWidgets.first().forEach { add(arranged(it.key, it.visible)) } },
        )
        put("courseCards", buildCourseCards(courses))
        put("lastNewsCheckAt", formatStamp(preferences.lastActivityPoll.first()))
        preferences.favoriteMensaId(orgId).first()?.let { put("favoriteCanteenId", it) }
        put("theme", preferences.theme.first().name)
        preferences.colorSchemeId.first()?.let { put("colorScheme", it) }
        put("followStudIpLanguage", preferences.followStudIpLanguage.first())
        preferences.studIpLanguage.first()?.let { put("studIpLanguage", it) }
        put("backgroundSyncEnabled", preferences.backgroundSyncEnabled.first())
        put("notificationsEnabled", preferences.notificationsEnabled.first())
        put("sessionRemindersEnabled", preferences.sessionRemindersEnabled.first())
        preferences.sessionReminderLeadMinutes.first()?.let { put("sessionReminderLeadMinutes", it) }
        put(
            "lowBarrierMode",
            preferences.accessibilityMode.first() == AccessibilityMode.LowBarrier,
        )
    }

    /** The arrangement of the course pages: the default, then the courses that have their own. */
    private suspend fun buildCourseCards(courses: List<Course>) = buildJsonArray {
        val own = courses.map { it.id to preferences.courseCards(it.id).first() }
        (listOf("default" to preferences.defaultCourseCards.first()) + own).forEach { (page, cards) ->
            if (cards.isNotEmpty()) add("$page (${cards.joinToString(", ") { arranged(it.key, it.visible) }})")
        }
    }

    private fun arranged(key: String, visible: Boolean) = "$key:${if (visible) "shown" else "hidden"}"

    /**
     * DSGVO Art. 17: erase everything held locally and return the app to login.
     * Runs the same teardown as sign-out, so the erase action can never wipe
     * less than a plain logout does – in the application scope, so leaving the
     * settings cannot cancel it half-way. The root shows the outcome.
     */
    fun deleteAllLocalData() {
        teardown.start(orgId, TeardownReason.EraseAll)
    }

    /**
     * The open stamp as an ISO-8601 instant. Readable in the PDF and still
     * unambiguous to a machine, and it does not shift with the device locale.
     */
    private fun formatStamp(epochSeconds: Long): String {
        val instant = Instant.ofEpochSecond(epochSeconds)
        return DateTimeFormatter.ISO_INSTANT.format(instant)
    }

    private fun strObj(id: String, title: String, sub: String?, vararg extra: Pair<String, String?>) =
        buildJsonObject {
            put("id", id)
            put("title", title)
            if (sub != null) put("detail", sub)
            extra.forEach { (key, value) -> if (value != null) put(key, value) }
        }

    private fun hhmm(minutes: Int) = "%02d:%02d".format(minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)

    /** ISO weekday name (1 = Monday), stable across locales for a machine-readable export. */
    private fun weekdayName(weekday: Int): String =
        runCatching { DayOfWeek.of(weekday).name.lowercase() }.getOrDefault(weekday.toString())

    /** What else is stored for the org, read up front so the JSON builder stays synchronous. */
    private class StoredExtras(
        val folders: List<Folder>,
        val files: List<FileRef>,
        val slots: List<ScheduleSlot>,
        val outbox: List<BlubberOutboxItem>,
        val chatDraft: BlubberPrivateChatDraft?,
        val hidden: List<HiddenAuthor>,
        val session: SessionState?,
    )

    companion object {
        private const val MINUTES_PER_HOUR = 60
        private val prettyJson = Json { prettyPrint = true }
    }
}
