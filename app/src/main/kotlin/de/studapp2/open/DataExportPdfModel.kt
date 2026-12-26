// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.content.Context
import android.text.format.Formatter
import androidx.annotation.StringRes
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

// What the data-export PDF shows, built from the export JSON alone: the PDF
// never reads anything the JSON does not hold, so it cannot say more than the
// machine-readable export. Long texts (descriptions, announcement, chat
// and forum texts) stay in the JSON; the PDF names where they are.

/** One label/value line of a card. */
internal data class ExportPdfRow(val label: String, val value: String)

/** One stored entry: a title and its details. */
internal data class ExportPdfCard(val title: String, val rows: List<ExportPdfRow>)

/** A section of the document: heading, one-line explanation and its entries. */
internal data class ExportPdfSection(val title: String, val subtitle: String, val cards: List<ExportPdfCard>)

/** A "what is not in this export" entry. */
internal data class ExportPdfExclusion(val label: String, val reason: String)

/** The cover page: when and for which university, the totals, the exclusions. */
internal data class ExportPdfCover(
    val created: String,
    val facts: List<ExportPdfRow>,
    val totals: List<Pair<String, Int>>,
    val exclusions: List<ExportPdfExclusion>,
)

/** The whole document. */
internal data class ExportPdfDocument(val cover: ExportPdfCover, val sections: List<ExportPdfSection>)

/** Longest title or value the PDF prints before cutting it with "…"; the JSON keeps the full text. */
private const val TEXT_LIMIT = 280

/** The exclusions, in the order of the JSON's `notIncluded`, merged where two lines say the same. */
internal val EXPORT_PDF_EXCLUSIONS: List<Pair<Int, Int>> = listOf(
    R.string.export_pdf_exclusion_tokens_label to R.string.export_pdf_exclusion_tokens_reason,
    R.string.export_pdf_exclusion_calendar_label to R.string.export_pdf_exclusion_calendar_reason,
    R.string.export_pdf_exclusion_message_bodies_label to R.string.export_pdf_exclusion_message_bodies_reason,
    R.string.export_pdf_exclusion_chat_window_label to R.string.export_pdf_exclusion_chat_window_reason,
    R.string.export_pdf_exclusion_forum_label to R.string.export_pdf_exclusion_forum_reason,
    R.string.export_pdf_exclusion_file_contents_label to R.string.export_pdf_exclusion_file_contents_reason,
    R.string.export_pdf_exclusion_downloads_label to R.string.export_pdf_exclusion_downloads_reason,
    R.string.export_pdf_exclusion_chat_pictures_label to R.string.export_pdf_exclusion_chat_pictures_reason,
    R.string.export_pdf_exclusion_copies_label to R.string.export_pdf_exclusion_copies_reason,
    R.string.export_pdf_exclusion_technical_label to R.string.export_pdf_exclusion_technical_reason,
)

/** Labels of the app-settings keys the export JSON writes; an unknown key shows under its own name. */
private val SETTING_LABELS = mapOf(
    "pinnedCourseIds" to R.string.export_pdf_setting_pinned,
    "homeWidgets" to R.string.export_pdf_setting_widgets,
    "courseCards" to R.string.export_pdf_setting_course_cards,
    "lastNewsCheckAt" to R.string.export_pdf_setting_last_news_check,
    "favoriteCanteenId" to R.string.export_pdf_setting_canteen,
    "theme" to R.string.export_pdf_setting_theme,
    "colorScheme" to R.string.export_pdf_setting_color_scheme,
    "followStudIpLanguage" to R.string.export_pdf_setting_follow_language,
    "studIpLanguage" to R.string.export_pdf_setting_studip_language,
    "backgroundSyncEnabled" to R.string.export_pdf_setting_background_sync,
    "notificationsEnabled" to R.string.export_pdf_setting_notifications,
    "sessionRemindersEnabled" to R.string.export_pdf_setting_reminders,
    "sessionReminderLeadMinutes" to R.string.export_pdf_setting_reminder_lead,
    "lowBarrierMode" to R.string.export_pdf_setting_low_barrier,
)

/**
 * Builds the document from the export [root], with texts from [context] and
 * times shown in [zone]. Sections follow the iOS order – profile, courses,
 * messages, opened files, chats, forum, app settings – and then what only the
 * Android export holds.
 */
internal fun buildExportPdfDocument(
    context: Context,
    root: JSONObject,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): ExportPdfDocument = ExportPdfMapper(context, zone).document(root, now)

private class ExportPdfMapper(private val context: Context, zone: ZoneId) {
    private val locale: Locale = context.resources.configuration.locales[0]
    private val dateTime: DateTimeFormatter =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).withZone(zone)

    private fun str(@StringRes id: Int) = context.getString(id)

    fun document(root: JSONObject, now: Instant): ExportPdfDocument {
        val sections = listOf(
            section(R.string.export_pdf_section_profile, R.string.export_pdf_section_profile_subtitle, profile(root)),
            section(R.string.export_pdf_section_courses, R.string.export_pdf_section_courses_subtitle, courses(root)),
            section(
                R.string.export_pdf_section_messages,
                R.string.export_pdf_section_messages_subtitle,
                messages(root),
            ),
            section(
                R.string.export_pdf_section_opened_files,
                R.string.export_pdf_section_opened_files_subtitle,
                openedFiles(root),
            ),
            section(R.string.export_pdf_section_chats, R.string.export_pdf_section_chats_subtitle, chats(root)),
            section(R.string.export_pdf_section_forum, R.string.export_pdf_section_forum_subtitle, forum(root)),
            section(
                R.string.export_pdf_section_settings,
                R.string.export_pdf_section_settings_subtitle,
                settings(root),
            ),
            section(
                R.string.export_pdf_section_announcements,
                R.string.export_pdf_section_announcements_subtitle,
                announcements(root),
            ),
            section(R.string.export_pdf_section_events, R.string.export_pdf_section_events_subtitle, events(root)),
            section(
                R.string.export_pdf_section_schedule,
                R.string.export_pdf_section_schedule_subtitle,
                schedule(root),
            ),
            section(R.string.export_pdf_section_files, R.string.export_pdf_section_files_subtitle, files(root)),
            section(R.string.export_pdf_section_unsent, R.string.export_pdf_section_unsent_subtitle, unsent(root)),
            section(R.string.export_pdf_section_hidden, R.string.export_pdf_section_hidden_subtitle, hidden(root)),
            section(
                R.string.export_pdf_section_enrolments,
                R.string.export_pdf_section_enrolments_subtitle,
                enrolments(root),
            ),
            section(R.string.export_pdf_section_session, R.string.export_pdf_section_session_subtitle, session(root)),
        )
        val session = root.optJSONObject("session")
        val facts = listOfNotNull(
            session?.text("organizationName")?.let { ExportPdfRow(str(R.string.export_pdf_org), it) },
            root.text("organization")?.let { ExportPdfRow(str(R.string.export_pdf_org_id), it) },
        )
        val cover = ExportPdfCover(
            created = dateTime.format(now),
            facts = facts,
            totals = sections.map { it.title to it.cards.size },
            exclusions = EXPORT_PDF_EXCLUSIONS.map { (label, reason) -> ExportPdfExclusion(str(label), str(reason)) },
        )
        return ExportPdfDocument(cover, sections)
    }

    private fun section(@StringRes title: Int, @StringRes subtitle: Int, cards: List<ExportPdfCard>) =
        ExportPdfSection(str(title), str(subtitle), cards)

    private fun row(@StringRes label: Int, value: String?): ExportPdfRow? =
        value?.takeIf { it.isNotBlank() }?.let { ExportPdfRow(str(label), it.cut()) }

    private fun card(title: String?, @StringRes fallback: Int, vararg rows: ExportPdfRow?) =
        ExportPdfCard(title?.takeIf { it.isNotBlank() }?.cut() ?: str(fallback), rows.filterNotNull())

    private fun profile(root: JSONObject): List<ExportPdfCard> {
        val p = root.optJSONObject("profile") ?: return emptyList()
        val name = p.text("fullName") ?: p.text("username")
        return listOf(
            card(
                name,
                R.string.export_pdf_value_no_title,
                row(R.string.export_pdf_row_display_name, p.text("fullName")),
                row(R.string.export_pdf_row_username, p.text("username")),
                row(R.string.export_pdf_row_email, p.text("email")),
            ),
        )
    }

    private fun courses(root: JSONObject) = root.objects("courses").map {
        card(
            it.text("title"),
            R.string.export_pdf_value_no_title,
            row(R.string.export_pdf_row_subtitle, it.text("detail")),
            row(R.string.export_pdf_row_course_id, it.text("id")),
        )
    }

    // The bodies are never stored, so a message is its subject, sender, date and read state.
    private fun messages(root: JSONObject) = root.objects("messages").map {
        card(
            it.text("title"),
            R.string.export_pdf_value_no_subject,
            row(R.string.export_pdf_row_sender, it.text("detail")),
            row(R.string.export_pdf_row_received, it.text("receivedAt")?.let(::time)),
            row(R.string.export_pdf_row_read, it.text("read")?.let { read -> yesNo(read == "true") }),
            row(R.string.export_pdf_row_content, str(R.string.export_pdf_value_content_not_stored)),
        )
    }

    // detail: "<opened at> · <mime type>"
    private fun openedFiles(root: JSONObject) = root.objects("openedFiles").map {
        val parts = it.text("detail").orEmpty().split(" · ")
        card(
            it.text("title"),
            R.string.export_pdf_value_no_title,
            row(R.string.export_pdf_row_last_opened, parts.getOrNull(0)?.let(::time)),
            row(R.string.export_pdf_row_type, parts.getOrNull(1)),
        )
    }

    private fun chats(root: JSONObject) = root.objects("chats").map {
        val readUpTo = it.optLong("readUpTo", 0L)
        card(
            it.text("name"),
            R.string.export_pdf_value_no_title,
            row(R.string.export_pdf_row_kind, chatKind(it.text("kind"))),
            row(R.string.export_pdf_row_stored_messages, (it.optJSONArray("messages")?.length() ?: 0).toString()),
            row(
                R.string.export_pdf_row_read_marker,
                if (readUpTo > 0) {
                    dateTime.format(Instant.ofEpochSecond(readUpTo))
                } else {
                    str(R.string.export_pdf_value_never)
                },
            ),
        )
    }

    private fun forum(root: JSONObject) = root.objects("forum").map {
        val postings = it.objects("postings")
        card(
            it.text("title"),
            R.string.export_pdf_value_no_title,
            row(R.string.export_pdf_row_course_id, it.text("courseId")),
            row(R.string.export_pdf_row_created, it.text("createdAt")?.let(::time)),
            row(R.string.export_pdf_row_stored_postings, postings.size.toString()),
            row(
                R.string.export_pdf_row_own_postings,
                postings.count { posting -> posting.optBoolean("own") }.toString(),
            ),
        )
    }

    private fun chatKind(kind: String?): String? = when (kind) {
        "public" -> str(R.string.export_pdf_value_chat_public)
        "private" -> str(R.string.export_pdf_value_chat_private)
        "course" -> str(R.string.export_pdf_value_chat_course)
        "institute" -> str(R.string.export_pdf_value_chat_institute)
        else -> kind
    }

    private fun enrolments(root: JSONObject) = root.objects("pendingEnrolments").map {
        card(
            it.text("title"),
            R.string.export_pdf_value_no_title,
            row(R.string.export_pdf_row_course_id, it.text("id")),
            row(R.string.export_pdf_row_enrolled_at, it.text("detail")?.let(::time)),
            row(R.string.export_pdf_row_last_checked, it.text("lastCheckedAt")?.let(::time)),
        )
    }

    private fun settings(root: JSONObject): List<ExportPdfCard> {
        val s = root.optJSONObject("settings") ?: return emptyList()
        val rows = s.keys().asSequence().map { key ->
            val label = SETTING_LABELS[key]?.let(::str) ?: key
            ExportPdfRow(label, settingValue(s.opt(key)).cut())
        }.toList()
        return listOf(ExportPdfCard(str(R.string.export_pdf_settings_card), rows))
    }

    private fun settingValue(value: Any?): String = when (value) {
        is Boolean -> yesNo(value)
        is JSONArray -> (0 until value.length()).joinToString(", ") { value.optString(it) }
            .ifBlank { str(R.string.export_pdf_value_none) }
        null, JSONObject.NULL -> str(R.string.export_pdf_value_none)
        else -> value.toString().ifBlank { str(R.string.export_pdf_value_none) }
    }

    private fun announcements(root: JSONObject) = root.objects("announcements").map {
        card(
            it.text("title"),
            R.string.export_pdf_value_no_title,
            row(R.string.export_pdf_row_created, it.text("detail")?.let(::time)),
            row(R.string.export_pdf_row_read, it.text("read")?.let { read -> yesNo(read == "true") }),
            row(R.string.export_pdf_row_course_id, it.text("courseId")),
        )
    }

    private fun events(root: JSONObject) = root.objects("events").map {
        card(
            it.text("title"),
            R.string.export_pdf_value_no_title,
            row(R.string.export_pdf_row_start, it.text("start")?.let(::time)),
            row(R.string.export_pdf_row_end, it.text("end")?.let(::time)),
            row(R.string.export_pdf_row_location, it.text("detail")),
        )
    }

    // detail: "<iso weekday name> HH:MM–HH:MM"
    private fun schedule(root: JSONObject) = root.objects("schedule").map {
        card(
            it.text("title"),
            R.string.export_pdf_value_no_title,
            row(R.string.export_pdf_row_time, it.text("detail")?.let(::weekdayTime)),
            row(R.string.export_pdf_row_location, it.text("location")),
        )
    }

    private fun weekdayTime(detail: String): String {
        val day = detail.substringBefore(' ')
        val name = runCatching { DayOfWeek.valueOf(day.uppercase(Locale.ROOT)) }.getOrNull()
            ?.getDisplayName(TextStyle.FULL, locale) ?: return detail
        return name + " " + detail.substringAfter(' ', "")
    }

    // Folders first, then the file entries – detail of a file: "<mime> · <size> B · <changed at>".
    private fun files(root: JSONObject): List<ExportPdfCard> {
        val folders = root.objects("folders").map {
            card(
                it.text("title"),
                R.string.export_pdf_value_no_title,
                row(R.string.export_pdf_row_kind, str(R.string.export_pdf_value_folder)),
                row(R.string.export_pdf_row_description, it.text("detail")),
                row(R.string.export_pdf_row_course_id, it.text("courseId")),
            )
        }
        val files = root.objects("files").map {
            val parts = it.text("detail").orEmpty().split(" · ")
            val bytes = parts.getOrNull(1)?.removeSuffix(" B")?.trim()?.toLongOrNull()
            card(
                it.text("title"),
                R.string.export_pdf_value_no_title,
                row(R.string.export_pdf_row_kind, str(R.string.export_pdf_value_file)),
                row(R.string.export_pdf_row_type, parts.getOrNull(0)),
                row(R.string.export_pdf_row_size, bytes?.let { size -> Formatter.formatShortFileSize(context, size) }),
                row(R.string.export_pdf_row_changed, parts.getOrNull(2)?.let(::time)),
                row(R.string.export_pdf_row_course_id, it.text("courseId")),
            )
        }
        return folders + files
    }

    // detail: "<created at> · <delivery state>"
    private fun unsent(root: JSONObject) = root.objects("unsentChatMessages").map {
        val parts = it.text("detail").orEmpty().split(" · ")
        card(
            it.text("title"),
            R.string.export_pdf_value_no_title,
            row(R.string.export_pdf_row_created, parts.getOrNull(0)?.let(::time)),
            row(R.string.export_pdf_row_status, parts.getOrNull(1)),
            row(R.string.export_pdf_row_channel, it.text("channel")),
        )
    } + listOfNotNull(root.optJSONObject("chatDraft")?.let(::chatDraft))

    private fun chatDraft(draft: JSONObject) = card(
        draft.text("text"),
        R.string.export_pdf_value_no_title,
        row(R.string.export_pdf_row_status, str(R.string.export_pdf_value_chat_draft)),
        row(R.string.export_pdf_row_people, draft.objects("people").mapNotNull { it.text("title") }.joinToString()),
        row(R.string.export_pdf_row_channel, draft.text("channel")),
    )

    private fun hidden(root: JSONObject) = root.objects("hiddenPeople").map {
        card(
            it.text("title"),
            R.string.export_pdf_value_no_title,
            row(R.string.export_pdf_row_hidden_at, it.text("detail")?.let(::time)),
        )
    }

    private fun session(root: JSONObject): List<ExportPdfCard> {
        val s = root.optJSONObject("session") ?: return emptyList()
        return listOf(
            card(
                s.text("organizationName") ?: s.text("organization"),
                R.string.export_pdf_value_no_title,
                row(R.string.export_pdf_org_id, s.text("organization")),
                row(R.string.export_pdf_row_api_url, s.text("apiUrl")),
                row(R.string.export_pdf_row_signed_in, s.text("signedInAt")?.let(::time)),
                row(R.string.export_pdf_row_last_foreground, s.text("lastForegroundAt")?.let(::time)),
            ),
        )
    }

    private fun yesNo(value: Boolean) = str(if (value) R.string.export_pdf_value_yes else R.string.export_pdf_value_no)

    /** An ISO-8601 instant from the JSON in the reader's date format; anything else as it is. */
    private fun time(iso: String): String =
        runCatching { dateTime.format(Instant.parse(iso.trim())) }.getOrDefault(iso)
}

private fun JSONObject.text(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

private fun JSONObject.objects(key: String): List<JSONObject> {
    val array = optJSONArray(key) ?: return emptyList()
    return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
}

private fun String.cut(): String = if (length > TEXT_LIMIT) take(TEXT_LIMIT).trimEnd() + "…" else this
