// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

/** Row limits for cached lists, so a screen never maps an entire table at once. */
object ListWindow {
    /** Rows a list screen loads first, and the step by which "load older" grows it. */
    const val PAGE = 500

    /** Rows shown by the home widgets. */
    const val HOME = 3

    /** No limit (SQLite `LIMIT -1`). Only for complete reads such as the data export. */
    const val ALL = -1
}
