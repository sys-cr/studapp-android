// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.isLargeTextScale
import de.studapp2.open.ui.theme.studAppColors

/**
 * The signed-in person at the top of the settings: initials on the accent
 * fill, name, institution, role and e-mail. Stacks below the initials at large
 * text sizes.
 */
@Composable
fun ProfileCard(
    viewModel: ProfileViewModel,
    orgName: String,
    modifier: Modifier = Modifier,
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    StudAppRimSurface(modifier.fillMaxWidth().testTag("settings.profile")) {
        Box(Modifier.padding(Spacing.l)) {
            val p = profile
            when {
                p != null -> ProfileContent(p, orgName)
                loading -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                }
                else -> ProfileErrorState()
            }
        }
    }
}

@Composable
private fun ProfileContent(p: UserProfile, orgName: String) {
    val colors = studAppColors()
    val avatar: @Composable () -> Unit = {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(colors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = p.initials,
                color = Color.White,
                fontSize = with(LocalDensity.current) { 20.dp.toSp() },
                fontWeight = FontWeight.Bold,
            )
        }
    }
    val details: @Composable (Modifier) -> Unit = { detailModifier ->
        Column(detailModifier) {
            Text(
                text = p.fullName.ifBlank { p.username },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            if (orgName.isNotBlank()) {
                Text(text = orgName, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(Spacing.s))
            RoleBadge(canonicalRoleRes(p.roles))
            p.email?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(Spacing.xxs))
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
    if (isLargeTextScale()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            avatar()
            details(Modifier)
        }
    } else {
        Row(verticalAlignment = Alignment.Top) {
            avatar()
            Spacer(Modifier.width(Spacing.m))
            details(Modifier.weight(1f))
        }
    }
}

/**
 * Resolves the single canonical Stud.IP role label, mirroring iOS's GlobalRole:
 * the highest-ranked role present wins (root > admin > dozent > tutor > autor > user).
 */
@StringRes
private fun canonicalRoleRes(roles: Set<String>): Int {
    val lowered = roles.map { it.lowercase() }.toSet()
    return when {
        "root" in lowered -> R.string.profile_role_root
        "admin" in lowered -> R.string.profile_role_admin
        "dozent" in lowered -> R.string.profile_role_dozent
        "tutor" in lowered -> R.string.profile_role_tutor
        "autor" in lowered -> R.string.profile_role_autor
        else -> R.string.profile_role_user
    }
}

/** Brand-tinted role pill, mirroring the iOS profile role capsule. */
@Composable
private fun RoleBadge(@StringRes labelRes: Int) {
    val colors = studAppColors()
    val label = stringResource(labelRes)
    val roleLabel = stringResource(R.string.profile_role)
    Box(
        Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(colors.accentSoft)
            .padding(horizontal = Spacing.s, vertical = Spacing.xxs)
            .semantics { contentDescription = "$roleLabel: $label" },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.accentOnSoft,
        )
    }
}

/** Inline profile error: warning icon + title + detail, mirroring iOS. */
@Composable
private fun ProfileErrorState() {
    val colors = studAppColors()
    Row(
        modifier = Modifier.padding(Spacing.l),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = colors.warning,
        )
        Spacer(Modifier.size(Spacing.s))
        Column {
            Text(
                text = stringResource(R.string.profile_error_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                text = stringResource(R.string.profile_error),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
