// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.R

/**
 * Renders a Stud.IP custom icon as a tint template, mirroring the SwiftUI
 * `StudAppIcon` view. The icon fills [size]×[size] and is tinted with [tint],
 * which defaults to the ambient content color so the icon follows whatever
 * slot it sits in - a navigation bar item, a list row, a button.
 *
 * The default is deliberately not `Color.Unspecified`: that value tells
 * [Icon] to apply no color filter at all, which would let the source vectors
 * paint their own black and leave them unreadable on a dark background.
 */
@Composable
fun StudAppIcon(
    symbol: StudAppSymbol,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
) {
    Icon(
        painter = painterResource(symbol.drawableRes),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint,
    )
}

/**
 * Catalogue of authentic Stud.IP domain icons, imported 1:1 from the iOS
 * asset catalog (which in turn mirrors `studip/public/assets/images/icons/black/`).
 *
 * The source vectors are solid black, so they are only ever drawn through a
 * tint: [StudAppIcon] applies the caller's `tint`, or the ambient content
 * color, exactly like the SwiftUI `StudAppIcon` renders SF-template style.
 *
 * @property drawableRes Vector drawable resource of the icon.
 */
enum class StudAppSymbol(@DrawableRes val drawableRes: Int) {
    /** Stud.IP `schedule` icon (timetable). */
    Schedule(R.drawable.ic_studip_schedule),

    /** Stud.IP `files` icon. */
    Files(R.drawable.ic_studip_files),

    /** Stud.IP `mail` icon (single message). */
    Mail(R.drawable.ic_studip_mail),

    /** Stud.IP `inbox` icon. */
    Inbox(R.drawable.ic_studip_inbox),

    /** Stud.IP `seminar` icon (course). */
    Seminar(R.drawable.ic_studip_seminar),

    /** Stud.IP `settings` icon. */
    Settings(R.drawable.ic_studip_settings),

    /** Stud.IP `home` icon. */
    Home(R.drawable.ic_studip_home),

    /** Stud.IP `home2` icon variant. */
    Home2(R.drawable.ic_studip_home2),

    /** Stud.IP `sidebar` icon. */
    Sidebar(R.drawable.ic_studip_sidebar),

    /** Stud.IP `news` icon (announcements). */
    News(R.drawable.ic_studip_news),

    /** Stud.IP `folder-full` icon. */
    FolderFull(R.drawable.ic_studip_folder_full),

    /** Stud.IP `topic` icon. */
    Topic(R.drawable.ic_studip_topic),

    /** Stud.IP `bib-pdf` icon (PDF document). */
    BibPdf(R.drawable.ic_studip_bib_pdf),

    /** Stud.IP `print` icon. */
    Print(R.drawable.ic_studip_print),

    /** Stud.IP `action` icon (three dots menu). */
    Action(R.drawable.ic_studip_action),

    /** Stud.IP `accept` icon (check mark). */
    Accept(R.drawable.ic_studip_accept),

    /** Stud.IP `check-circle` icon. */
    CheckCircle(R.drawable.ic_studip_check_circle),

    /** Stud.IP `archive2` icon. */
    Archive2(R.drawable.ic_studip_archive2),

    /** Stud.IP `archive3` icon. */
    Archive3(R.drawable.ic_studip_archive3),

    /** Stud.IP `add` icon (plus). */
    Add(R.drawable.ic_studip_add),

    /** Stud.IP `notification` icon. */
    Notification(R.drawable.ic_studip_notification),

    /** Stud.IP `arr_1sort` icon (sort order). */
    Sort(R.drawable.ic_studip_arr_1sort),

    /** Stud.IP `tools` icon. */
    Tools(R.drawable.ic_studip_tools),

    /** Stud.IP `settings2` icon variant. */
    Settings2(R.drawable.ic_studip_settings2),

    /** Stud.IP `mail-multi` icon (mass mail). */
    MailMulti(R.drawable.ic_studip_mail_multi),

    /** Stud.IP `persons2` icon (participants). */
    Persons2(R.drawable.ic_studip_persons2),

    /** Stud.IP `wiki` icon. */
    Wiki(R.drawable.ic_studip_wiki),

    /** Stud.IP `courseware` icon. */
    Courseware(R.drawable.ic_studip_courseware),

    /** Stud.IP `forum` icon. */
    Forum(R.drawable.ic_studip_forum),

    /** Stud.IP `evaluation` icon. */
    Evaluation(R.drawable.ic_studip_evaluation),

    /** Stud.IP `person` icon (lecturers, a single person). */
    Person(R.drawable.ic_studip_person),

    /** Stud.IP `blubber` icon (chat). */
    Blubber(R.drawable.ic_studip_blubber),
}
