// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * Writes the export JSON to the cache and opens the system share sheet.
 * Returns true on success; false if writing or sharing failed (caller alerts).
 */
internal fun shareExportJson(context: Context, json: String): Boolean = runCatching {
    val dir = File(context.cacheDir, "export").apply { mkdirs() }
    val file = File(dir, "studapp-data-export.json").apply { writeText(json) }
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, null))
}.isSuccess
