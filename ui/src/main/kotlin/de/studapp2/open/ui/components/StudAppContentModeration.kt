// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.ui.R

/**
 * Reports an item to [recipient] in the user's own mail app; nothing leaves the
 * device before they send the mail themselves. Without a mail app a dialog
 * names the address and can copy it.
 */
@Composable
fun contentReporter(recipient: ContentReport.Recipient?): (ContentReport.Item) -> Unit {
    val context = LocalContext.current
    var hasNoMailApp by rememberSaveable { mutableStateOf(false) }
    if (hasNoMailApp && recipient != null) {
        NoMailAppDialog(recipient.address, onDismiss = { hasNoMailApp = false })
    }
    return { item -> if (recipient != null) hasNoMailApp = !openReportMail(context, recipient, item) }
}

/** False when no app takes the mail. */
private fun openReportMail(context: Context, recipient: ContentReport.Recipient, item: ContentReport.Item): Boolean {
    val site = recipient.siteWithoutAddress?.let { context.getString(R.string.ui_ugc_report_site, it) }.orEmpty()
    val uri = ContentReport.mailtoUri(
        address = recipient.address,
        subject = context.getString(R.string.ui_ugc_report_subject),
        body = context.getString(R.string.ui_ugc_report_body, ContentReport.reference(item)) + site,
    ) ?: return false
    return runCatching {
        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}

@Composable
private fun NoMailAppDialog(address: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_ugc_no_mail_title)) },
        text = { Text(stringResource(R.string.ui_ugc_no_mail_message, address)) },
        confirmButton = {
            TextButton(
                onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText(null, address))
                    onDismiss()
                },
            ) { Text(stringResource(R.string.ui_ugc_no_mail_copy)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_ugc_cancel)) } },
    )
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
