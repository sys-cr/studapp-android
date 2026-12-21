// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/** App-wide appearance override – mirrors the iOS AppColorSchemeOverride. */
enum class ThemePreference {
    /** Follow the system setting. */
    System,

    /** Always use the light appearance. */
    Light,

    /** Always use the dark appearance. */
    Dark,
}
