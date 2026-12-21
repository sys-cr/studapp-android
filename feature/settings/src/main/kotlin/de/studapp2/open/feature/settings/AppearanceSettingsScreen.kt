// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.studapp2.open.ui.components.StudAppColorSchemeCard
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppTileGrid
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.StudAppColorScheme
import de.studapp2.open.ui.theme.studAppColors

/**
 * Settings subpage "Appearance": light/dark mode of the app, the colour scheme
 * and the low-barrier mode. The school's scheme and Aurora span the full width,
 * the others sit in rows of two (one at large text sizes). Every choice applies
 * at once.
 */
@Composable
internal fun AppearanceSettingsScreen(
    state: SettingsUiState,
    locationScheme: StudAppColorScheme?,
    actions: SettingsPreferenceActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val choices = StudAppColorScheme.choices(locationScheme)
    val activeId = StudAppColorScheme.resolve(state.colorSchemeId, locationScheme).id
    // The school's scheme, Aurora and the classic Stud.IP blue get full width.
    val (wide, narrow) = choices.partition { it.id in WIDE_SCHEMES }
    val card: @Composable (StudAppColorScheme, Modifier) -> Unit = { scheme, cardModifier ->
        StudAppColorSchemeCard(
            scheme = scheme,
            name = stringResource(schemeName(scheme.id)),
            detail = stringResource(schemeDetail(scheme.id)),
            isSelected = scheme.id == activeId,
            onClick = { actions.onColorSchemeChange(scheme.id) },
            modifier = cardModifier.testTag("settings.color_scheme.${scheme.id}"),
        )
    }
    StudAppPageBackground(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomBarInset())) {
            BackNavStrip(title = stringResource(R.string.settings_section_appearance), onBack = onBack)
            Column(
                Modifier.padding(horizontal = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                SubpageHeading(stringResource(R.string.settings_appearance_mode))
                ThemeSelector(selected = state.theme, onSelect = actions.onThemeChange)
                Footnote(stringResource(R.string.settings_appearance_footer))

                Spacer(Modifier.height(Spacing.s))
                SubpageHeading(stringResource(R.string.settings_color_scheme_label))
                wide.forEach { card(it, Modifier.fillMaxWidth()) }
                StudAppTileGrid(narrow) { scheme, tileModifier -> card(scheme, tileModifier) }
                Footnote(stringResource(R.string.settings_color_scheme_footer))

                Spacer(Modifier.height(Spacing.s))
            }
            Column(Modifier.padding(horizontal = Spacing.l)) {
                SettingsGroup(stringResource(R.string.settings_section_accessibility)) {
                    ToggleRow(
                        title = stringResource(R.string.settings_low_barrier_title),
                        subtitle = stringResource(R.string.settings_low_barrier_subtitle),
                        checked = state.lowBarrierMode,
                        onCheckedChange = actions.onLowBarrierChange,
                        modifier = Modifier.testTag("settings.toggle.low_barrier"),
                    )
                }
            }
            Spacer(Modifier.height(Spacing.xxl))
        }
    }
}

private val WIDE_SCHEMES = setOf(StudAppColorScheme.LOCATION_ID, "aurora", "studip")

/** Name and description of each scheme, by id; unknown ids read as Aurora. */
private val SCHEME_TEXTS: Map<String, Pair<Int, Int>> = mapOf(
    StudAppColorScheme.LOCATION_ID to
        (R.string.settings_color_scheme_location_name to R.string.settings_color_scheme_location_detail),
    "aurora" to (R.string.settings_color_scheme_aurora_name to R.string.settings_color_scheme_aurora_detail),
    "studip" to (R.string.settings_color_scheme_studip_name to R.string.settings_color_scheme_studip_detail),
    "graphite" to (R.string.settings_color_scheme_graphite_name to R.string.settings_color_scheme_graphite_detail),
    "lagoon" to (R.string.settings_color_scheme_lagoon_name to R.string.settings_color_scheme_lagoon_detail),
    "forest" to (R.string.settings_color_scheme_forest_name to R.string.settings_color_scheme_forest_detail),
    "night" to (R.string.settings_color_scheme_night_name to R.string.settings_color_scheme_night_detail),
    "sunset" to (R.string.settings_color_scheme_sunset_name to R.string.settings_color_scheme_sunset_detail),
    "sunrise" to (R.string.settings_color_scheme_sunrise_name to R.string.settings_color_scheme_sunrise_detail),
    "bonbon" to (R.string.settings_color_scheme_bonbon_name to R.string.settings_color_scheme_bonbon_detail),
    "glacier" to (R.string.settings_color_scheme_glacier_name to R.string.settings_color_scheme_glacier_detail),
)

private fun schemeTexts(id: String): Pair<Int, Int> = SCHEME_TEXTS[id] ?: SCHEME_TEXTS.getValue("aurora")

private fun schemeName(id: String): Int = schemeTexts(id).first

private fun schemeDetail(id: String): Int = schemeTexts(id).second

/** Name of a scheme for summaries elsewhere in settings. */
internal fun schemeNameRes(id: String): Int = schemeName(id)

@Composable
internal fun SubpageHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = studAppColors().onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Spacing.xs),
    )
}

@Composable
internal fun Footnote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = studAppColors().onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Spacing.xs),
    )
}
