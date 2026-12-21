// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

/** Action a pinned course card can pre-trigger when it opens the course detail. */
enum class CourseQuickAction {
    MassMail,
    Announce,
    Participants,
    Upload,
}
