// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.ThemePreference
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.components.StudAppSectionHeading
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.isLargeTextScale
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** Back-nav strip used by the settings root and its sub-screens. */
@Composable
internal fun BackNavStrip(title: String, onBack: () -> Unit) {
    val colors = studAppColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = Spacing.s, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.settings_back),
                tint = colors.onBackground,
            )
        }
        Spacer(Modifier.size(Spacing.xs))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
        )
    }
}

/**
 * A settings group: quiet heading (left out when [title] is `null`), rows in
 * a surface with the scheme's rim, an optional footnote below.
 */
@Composable
internal fun SettingsGroup(
    title: String?,
    footer: String? = null,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        title?.let { StudAppSectionHeading(it) }
        StudAppRimSurface(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs)) { content() }
        }
        footer?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = studAppColors().onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.xs),
            )
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    val alpha = if (enabled) 1f else 0.4f
    // The whole row is the switch, so TalkBack reads its label with it.
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Spacing.s)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onBackground.copy(alpha = alpha),
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant.copy(alpha = alpha),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.accent),
        )
    }
}

@Composable
internal fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    danger: Boolean = false,
    trailingExternal: Boolean = false,
    busy: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    /** Determinate progress shown as a bar under the subtitle, from 0 to 1; `null` shows none. */
    progress: Float? = null,
    /** Drawn in place of [icon] (e.g. the institution's logo); gets the glyph's tint. */
    leading: (@Composable (tint: Color) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = studAppColors()
    val tint = if (danger) colors.danger else colors.accent
    val titleColor = if (danger) colors.dangerOnSurface else colors.onBackground
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.button))
            .clickable(
                enabled = enabled,
                onClickLabel = stringResource(UiR.string.ui_a11y_open),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Bare tinted glyph (no filled circle), matching the iOS settings rows.
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            if (leading != null) {
                leading(tint)
            } else {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.size(Spacing.m))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = colors.accent,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs).testTag("settings.row.progress"),
                )
            }
        }
        when {
            busy -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = colors.accent,
            )
            trailingExternal -> Icon(
                Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                modifier = Modifier.size(18.dp),
            )
            else -> Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
internal fun InfoRow(icon: ImageVector, title: String, value: String) {
    val colors = studAppColors()
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Bare brand-tinted glyph (no filled circle), matching the iOS settings rows.
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.size(Spacing.m))
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onBackground,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun ThemeSelector(selected: ThemePreference, onSelect: (ThemePreference) -> Unit) {
    ChipRow(
        options = listOf(
            ThemePreference.System to stringResource(R.string.settings_theme_system),
            ThemePreference.Light to stringResource(R.string.settings_theme_light),
            ThemePreference.Dark to stringResource(R.string.settings_theme_dark),
        ),
        selected = selected,
        onSelect = onSelect,
    )
}

@Composable
internal fun LanguageSelector(selected: String, onSelect: (String) -> Unit) {
    ChipRow(
        options = listOf(
            "system" to stringResource(R.string.settings_lang_system),
            "de" to stringResource(R.string.settings_lang_de),
            "en" to stringResource(R.string.settings_lang_en),
        ),
        selected = selected,
        onSelect = onSelect,
    )
}

/**
 * A choice of a few options as chips side by side, one below the other at
 * large text sizes. The chosen one is filled, bold and announced as selected.
 */
@Composable
internal fun <T> ChipRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chip: @Composable (Pair<T, String>, Modifier) -> Unit = { (value, label), chipModifier ->
        ThemeChip(label = label, isSelected = value == selected, onClick = { onSelect(value) }, modifier = chipModifier)
    }
    if (isLargeTextScale()) {
        Column(modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            options.forEach { chip(it, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(
            modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { chip(it, Modifier.weight(1f)) }
        }
    }
}

@Composable
internal fun ThemeChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    Box(
        modifier
            .clip(RoundedCornerShape(Radius.button))
            .background(if (isSelected) colors.accentSoft else Color.Transparent)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = HitTarget.minimum)
            .padding(vertical = Spacing.s),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            color = if (isSelected) colors.accentOnSoft else colors.onSurfaceVariant,
        )
    }
}

@Composable
internal fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = studAppColors()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = colors.dangerOnSurface)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
internal fun RowDivider() {
    val colors = studAppColors()
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs)
            .height(0.5.dp)
            .background(colors.separator),
    )
}
