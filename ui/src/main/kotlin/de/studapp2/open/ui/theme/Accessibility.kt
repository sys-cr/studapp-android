// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.theme

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

/**
 * True when opaque, higher-contrast surfaces should replace the decorative
 * translucent / Aurora-wash "liquid glass" look. Combines the **system**
 * "High contrast text" setting with the **app-internal** low-barrier mode
 * ([LocalLowBarrier], the Settings toggle) – either forces the opaque path.
 * Status/contrast must never rely on translucency; this is its opaque alternative.
 */
@Composable
fun rememberHighContrast(): Boolean = rememberSystemHighContrast() || LocalLowBarrier.current

/** The system "High contrast text" setting alone. */
@Composable
internal fun rememberSystemHighContrast(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1
        }.getOrDefault(false)
    }
}

/**
 * True when the user asked the system to reduce motion – Android expresses this
 * as an animator duration scale of 0 (Developer options / Accessibility). The
 * app-internal low-barrier mode also implies it. Callers replace looping or
 * decorative animations with a static state (the Android pendant to the iOS
 * `reduceMotion` environment value).
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    val animatorScaleOff = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    return animatorScaleOff || LocalLowBarrier.current
}

/**
 * Whether the reader has turned the type size up far enough that side-by-side
 * controls stop fitting. Above this point a layout stacks rather than letting
 * words break mid-syllable.
 */
@Composable
fun isLargeTextScale(): Boolean = LocalConfiguration.current.fontScale >= LARGE_TEXT_SCALE

/** From here on, two controls no longer fit next to each other. */
private const val LARGE_TEXT_SCALE = 1.3f
