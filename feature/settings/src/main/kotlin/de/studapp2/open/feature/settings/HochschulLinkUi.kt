// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Support
import androidx.compose.ui.graphics.vector.ImageVector
import de.studapp2.open.core.domain.ExternalLinkType

/** Quick-access tiles above the university's support: what students open throughout the semester. */
internal val QUICK_LINKS_BEFORE_SUPPORT = listOf(
    ExternalLinkType.CampusManagement,
    ExternalLinkType.Library,
    ExternalLinkType.Mensa,
)

/** Quick-access tiles below the university's support. */
internal val QUICK_LINKS_AFTER_SUPPORT = listOf(
    ExternalLinkType.ItHelp,
    ExternalLinkType.Homepage,
    ExternalLinkType.PrivacyPolicy,
    ExternalLinkType.Other,
)

/**
 * UI mapping for the institution's quick-access tiles: a Material icon close
 * to the iOS symbol and a localized default label per link type. Platform-identical labels to iOS.
 */
internal fun ExternalLinkType.settingsIcon(): ImageVector = when (this) {
    ExternalLinkType.CampusManagement -> Icons.Outlined.School
    ExternalLinkType.Homepage -> Icons.Outlined.Language
    ExternalLinkType.Mensa -> Icons.Outlined.Restaurant
    ExternalLinkType.Library -> Icons.Outlined.LocalLibrary
    ExternalLinkType.ItHelp -> Icons.Outlined.Support
    ExternalLinkType.PrivacyPolicy -> Icons.Outlined.Shield
    ExternalLinkType.Other -> Icons.Outlined.Link
}

@StringRes
internal fun ExternalLinkType.defaultLabelRes(): Int = when (this) {
    ExternalLinkType.CampusManagement -> R.string.settings_link_campus_management
    ExternalLinkType.Homepage -> R.string.settings_link_homepage
    ExternalLinkType.Mensa -> R.string.settings_link_mensa
    ExternalLinkType.Library -> R.string.settings_link_library
    ExternalLinkType.ItHelp -> R.string.settings_link_it_help
    ExternalLinkType.PrivacyPolicy -> R.string.privacy_institution_link
    ExternalLinkType.Other -> R.string.settings_link_other
}
