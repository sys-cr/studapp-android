// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import de.studapp2.open.ui.components.LocalHtmlAsText
import de.studapp2.open.ui.components.LocalNowMillis
import de.studapp2.open.ui.theme.StudAppTheme
import org.robolectric.RuntimeEnvironment
import java.util.TimeZone

/** Reference images, relative to the module directory (Git LFS, see .gitattributes). */
private const val SNAPSHOT_DIR = "src/test/snapshots"

/** Tolerated share of differing pixels; absorbs font anti-aliasing differences between hosts. */
private const val CHANGE_THRESHOLD = 0.01f

private val options = RoborazziOptions(
    compareOptions = RoborazziOptions.CompareOptions(changeThreshold = CHANGE_THRESHOLD),
)

/**
 * Captures [content] in light and dark mode at font scale 1.0 and 2.0, as
 * `<name>_<light|dark>_font<1.0|2.0>.png` in the snapshot directory. Times render in UTC.
 */
/** Five hours after the fixtures' reference time. */
private const val SNAPSHOT_NOW_MILLIS = (SnapshotFixtures.START + 5 * 3_600) * 1_000

internal fun snapshotMatrix(name: String, content: @Composable () -> Unit) {
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    for (dark in listOf(false, true)) {
        for (fontScale in listOf(1f, 2f)) {
            RuntimeEnvironment.setQualifiers(if (dark) "+night" else "+notnight")
            RuntimeEnvironment.setFontScale(fontScale)
            val mode = if (dark) "dark" else "light"
            captureRoboImage("$SNAPSHOT_DIR/${name}_${mode}_font$fontScale.png", options) {
                // Relative times ("5 hours ago") are measured against a fixed instant.
                CompositionLocalProvider(
                    LocalNowMillis provides { SNAPSHOT_NOW_MILLIS },
                    LocalHtmlAsText provides true,
                ) {
                    StudAppTheme {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                            content()
                        }
                    }
                }
            }
        }
    }
}

/**
 * Captures [content] with the increased-contrast colours (the low-barrier
 * mode, the same values the system's high-contrast text selects) in light
 * and dark, as `<name>_contrast_<light|dark>_font1.0.png`.
 */
internal fun snapshotHighContrast(name: String, content: @Composable () -> Unit) {
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    for (dark in listOf(false, true)) {
        RuntimeEnvironment.setQualifiers(if (dark) "+night" else "+notnight")
        RuntimeEnvironment.setFontScale(1f)
        val mode = if (dark) "dark" else "light"
        captureRoboImage("$SNAPSHOT_DIR/${name}_contrast_${mode}_font1.0.png", options) {
            CompositionLocalProvider(
                LocalNowMillis provides { SNAPSHOT_NOW_MILLIS },
                LocalHtmlAsText provides true,
            ) {
                StudAppTheme(darkTheme = dark, lowBarrier = true) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        content()
                    }
                }
            }
        }
    }
}
