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

    /** Stud.IP `seminar` icon (course). */
    Seminar(R.drawable.ic_studip_seminar),

    /** Stud.IP `home` icon. */
    Home(R.drawable.ic_studip_home),

    /** Stud.IP `home2` icon variant. */
    Home2(R.drawable.ic_studip_home2),

    /** Stud.IP `folder-full` icon. */
    FolderFull(R.drawable.ic_studip_folder_full),

    /** Stud.IP `bib-pdf` icon (PDF document). */
    BibPdf(R.drawable.ic_studip_bib_pdf),

    /** Stud.IP `action` icon (three dots menu). */
    Action(R.drawable.ic_studip_action),

    /** Stud.IP `courseware` icon. */
    Courseware(R.drawable.ic_studip_courseware),

    /** Stud.IP `forum` icon. */
    Forum(R.drawable.ic_studip_forum),

    /** Stud.IP `blubber` icon (chat). */
    Blubber(R.drawable.ic_studip_blubber),
}
