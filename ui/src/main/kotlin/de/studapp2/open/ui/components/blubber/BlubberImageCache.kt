// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import android.content.Context
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Drops the pictures [BlubberMessageImages] loaded: the shared image loader
 * keeps them in memory and in `cache/image_cache`, outside every store the
 * sign-out wipe knows about.
 */
@OptIn(ExperimentalCoilApi::class)
suspend fun clearBlubberImageCaches(context: Context) {
    val loader = context.imageLoader
    loader.memoryCache?.clear()
    withContext(Dispatchers.IO) { loader.diskCache?.clear() }
}
