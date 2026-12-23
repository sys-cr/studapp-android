// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.graphics.drawable.ColorDrawable
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.intercept.Interceptor
import coil.request.ImageResult
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import org.robolectric.RuntimeEnvironment

/** Runs [block] with an image loader that serves one plain tone, so no snapshot needs the network. */
internal fun withSolidPictures(block: () -> Unit) {
    Coil.setImageLoader(
        ImageLoader.Builder(RuntimeEnvironment.getApplication())
            .dispatcher(Dispatchers.Main.immediate)
            .components { add(SolidPicture) }
            .build(),
    )
    try {
        block()
    } finally {
        Coil.reset()
    }
}

/** Answers every image request with one solid tone. */
private object SolidPicture : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult = SuccessResult(
        drawable = ColorDrawable(0xFF2E7D6B.toInt()),
        request = chain.request,
        dataSource = DataSource.MEMORY,
    )
}
