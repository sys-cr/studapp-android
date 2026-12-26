// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.content.Context
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Directory under `filesDir` the recognition data is unpacked into. Tesseract
 * reads it from a file path, so the data cannot stay in the asset archive.
 */
internal const val TESSDATA_DIR = "tessdata"

/** German and English, the two languages the app itself speaks. */
private const val RECOGNITION_LANGUAGES = "deu+eng"

/** The data files in `src/main/assets/tessdata`; see THIRD-PARTY-NOTICES. */
internal val RECOGNITION_DATA = listOf("deu.traineddata", "eng.traineddata")

/** Name of a file handed to the upload path, so both formats are named alike. */
internal fun scanFileName(extension: String, now: Long) = "Scan-$now.$extension"

/** Pages read as one text: empty pages leave no gap, the page order is kept. */
internal fun joinScanPages(pages: List<String>): String = pages
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .joinToString("\n\n")

/**
 * Reads the text of photographed pages with Tesseract, on the device.
 *
 * Tesseract was chosen over the usual Android library for the same reason the
 * scanner itself was built from platform parts: ML Kit reports usage
 * diagnostics and an installation identifier to Google, and the app reports
 * nothing anywhere. The price is the recognition data in the app package and a
 * weaker result on a page that is photographed crookedly – nothing crops or
 * straightens the pages, so the photo decides the quality.
 *
 * Recognised text is personal content: it is never logged, and it only ever
 * leaves the device as the file the person uploads themself.
 */
internal class ScanTextRecognizer(private val context: Context) {

    /**
     * The text of [photos], or null when the recognition could not run at all.
     * An empty result means the pages carried no readable text.
     */
    suspend fun recognize(photos: List<File>): String? = withContext(Dispatchers.Default) {
        val dataPath = unpackedData() ?: return@withContext null
        runCatching {
            val api = TessBaseAPI()
            try {
                if (!api.init(dataPath.path, RECOGNITION_LANGUAGES, TessBaseAPI.OEM_LSTM_ONLY)) return@runCatching null
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
                joinScanPages(
                    photos.mapNotNull {
                        ensureActive()
                        readPage(api, it)
                    },
                )
            } finally {
                api.recycle()
            }
        }.getOrNull()
    }

    /** Reads one page; a photo that cannot be decoded is skipped, not failed. */
    private fun readPage(api: TessBaseAPI, photo: File): String? {
        val page = decodeUpright(photo) ?: return null
        return try {
            api.setImage(page)
            api.getUTF8Text()
        } finally {
            page.recycle()
        }
    }

    /**
     * Copies the recognition data out of the app package once and answers the
     * directory that holds the `tessdata` folder, or null when a file could not
     * be written. Each file is written beside its target and moved into place,
     * so an interrupted copy never leaves half a language behind.
     */
    private fun unpackedData(): File? {
        val root = context.filesDir
        val dir = File(root, TESSDATA_DIR)
        if (!dir.exists() && !dir.mkdirs()) return null
        RECOGNITION_DATA.forEach { name ->
            val target = File(dir, name)
            if (target.length() > 0) return@forEach
            val part = File(dir, "$name.part")
            val copied = runCatching {
                context.assets.open("$TESSDATA_DIR/$name").use { source ->
                    part.outputStream().use(source::copyTo)
                }
            }.isSuccess
            if (!copied || !part.renameTo(target)) {
                part.delete()
                return null
            }
        }
        return root
    }
}
