// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Shield
import androidx.compose.ui.graphics.vector.ImageVector
import de.studapp2.open.core.domain.ExternalLinkType

/**
 * UI mapping for the "Meine Hochschule" link rows: a Material icon and a
 * localized default label per link type. Platform-identical labels to iOS.
 */
internal fun ExternalLinkType.settingsIcon(): ImageVector = when (this) {
    ExternalLinkType.CampusManagement -> Icons.Filled.School
    ExternalLinkType.Homepage -> Icons.Filled.Public
    ExternalLinkType.Mensa -> Icons.Filled.Restaurant
    ExternalLinkType.Library -> Icons.Filled.LocalLibrary
    ExternalLinkType.ItHelp -> Icons.AutoMirrored.Filled.HelpOutline
    ExternalLinkType.PrivacyPolicy -> Icons.Filled.Shield
    ExternalLinkType.Other -> Icons.Filled.Link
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
