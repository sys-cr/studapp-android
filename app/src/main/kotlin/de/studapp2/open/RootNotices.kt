// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.core.domain.OrganizationDisclaimer
import de.studapp2.open.data.jsonapi.JsonApiServerProblem

/**
 * The reportable-problem notice: the HTTP status, the app-connect code if the
 * plugin named one, and the log reference if it set one, with a line asking
 * the person to report it. The details can be copied, and mailed where the
 * institution names a support address. The request already failed; this only
 * tells them what to hand to support.
 */
@Composable
internal fun ServerProblemDialog(notice: ServerProblemNotice, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val details = problemDetails(notice.problem)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.problem_title)) },
        text = {
            val text = listOf(
                stringResource(R.string.problem_intro),
                details,
                stringResource(R.string.problem_report),
            )
            Text(text.joinToString("\n\n"), modifier = Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.problem_dismiss)) } },
        dismissButton = {
            TextButton(onClick = { copyProblem(context, details) }) { Text(stringResource(R.string.problem_copy)) }
            notice.supportAddress?.let { address ->
                TextButton(
                    onClick = {
                        mailProblem(context, address, details)
                        onDismiss()
                    },
                ) { Text(stringResource(R.string.problem_mail)) }
            }
        },
    )
}

/** Status, code and reference, one per line; what the server did not name is left out. */
@Composable
private fun problemDetails(problem: JsonApiServerProblem): String = listOfNotNull(
    stringResource(R.string.problem_status, problem.status),
    problem.code?.let { stringResource(R.string.problem_code, it) },
    problem.reference?.let { stringResource(R.string.problem_reference, it) },
).joinToString("\n")

private fun copyProblem(context: Context, details: String) {
    val label = context.getString(R.string.problem_title)
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, details))
}

/** Opens a prepared mail to the institution's support; nothing leaves the device before the person sends it. */
private fun mailProblem(context: Context, address: String, details: String) {
    val uri = ContentReport.mailtoUri(
        address = address,
        subject = context.getString(R.string.problem_mail_subject),
        body = context.getString(R.string.problem_mail_body, details),
    ) ?: return
    runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse(uri))) }
}

/**
 * The operator's site notice, shown once after connecting. Blocking: there is
 * no dismiss button, and back-press and tap-outside are disabled, so the person
 * leaves it only through the confirm button, which records the shown version.
 * The notice text is the operator's own words and is shown unchanged, in the
 * language the app has at the moment.
 */
@Composable
internal fun DisclaimerDialog(disclaimer: OrganizationDisclaimer, onConfirm: () -> Unit) {
    val language = LocalConfiguration.current.locales[0].language
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.disclaimer_title)) },
        text = {
            Text(
                disclaimer.textForLanguage(language),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.disclaimer_confirm)) }
        },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    )
}
