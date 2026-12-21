// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.ui.R

/**
 * Opens the mail app with a report of one item to [address] (see
 * [ContentReport.recipient]). Nothing leaves the device before the user sends the mail
 * themselves. Returns false when there is no usable address or no mail app.
 */
fun launchContentReport(context: Context, address: String?, item: ContentReport.Item): Boolean {
    val reference = ContentReport.reference(item)
    val uri = ContentReport.mailtoUri(
        address = address,
        subject = context.getString(R.string.ui_ugc_report_subject),
        body = context.getString(R.string.ui_ugc_report_body, reference),
    ) ?: return false
    return runCatching {
        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}

/**
 * Asks before hiding a person: what it does (this device only, the person is
 * not told) and where it is undone.
 */
@Composable
fun StudAppHidePersonDialog(name: String?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (name.isNullOrBlank()) {
                    stringResource(R.string.ui_ugc_hide_title_unnamed)
                } else {
                    stringResource(R.string.ui_ugc_hide_title, name)
                },
            )
        },
        text = { Text(stringResource(R.string.ui_ugc_hide_message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.ui_ugc_hide_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_ugc_cancel)) } },
    )
}
