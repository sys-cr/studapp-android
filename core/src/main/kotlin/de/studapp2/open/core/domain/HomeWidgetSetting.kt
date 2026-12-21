// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * One Home-cover widget's placement : its stable [key] plus whether it is
 * currently [visible]. The list order is the on-screen order. Keys are stable
 * identifiers ("schedule", "announcements", "courses", …) so new widgets can be
 * appended without breaking a persisted config.
 *
 * @property key Stable widget identifier.
 * @property visible Whether the widget is shown on the Home cover.
 */
data class HomeWidgetSetting(
    val key: String,
    val visible: Boolean,
)

/**
 * Reconciles a persisted widget config with the app's current [defaults]:
 * keeps the user's order and visibility, appends widgets introduced after the
 * config was saved (at their default visibility), and drops keys the app no
 * longer knows. Without this, a config persisted by an older app version would
 * permanently hide every widget added since – on screen and in the editor.
 */
fun List<HomeWidgetSetting>.mergedWithDefaults(
    defaults: List<HomeWidgetSetting>,
): List<HomeWidgetSetting> {
    if (isEmpty()) return defaults
    val knownKeys = defaults.map { it.key }.toSet()
    val kept = filter { it.key in knownKeys }
    return kept + defaults.filter { d -> kept.none { it.key == d.key } }
}
