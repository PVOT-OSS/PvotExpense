// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.prauga.expense.capture.SmsSource
import org.prauga.expense.ui.AppEvent
import org.prauga.expense.ui.BackupEvent
import org.prauga.expense.ui.SettingsEvent

internal fun granted(context: Context, permissions: Array<String>) = permissions.all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

internal fun listenerEnabled(context: Context) =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

private fun Context.persist(uri: Uri, write: Boolean) {
    val flags =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or
            (if (write) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
    runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
}

internal class SettingsLaunchers(
    val notificationPermission: ManagedActivityResultLauncher<String, Boolean>,
    val smsPermission: ManagedActivityResultLauncher<Array<String>, Map<String, Boolean>>,
    val folder: ManagedActivityResultLauncher<Uri?, Uri?>,
    val restore: ManagedActivityResultLauncher<Array<String>, Uri?>,
    val exportCsv: ManagedActivityResultLauncher<String, Uri?>,
    val importCsv: ManagedActivityResultLauncher<Array<String>, Uri?>,
) {
    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@Composable
internal fun rememberSettingsLaunchers(
    onEvent: (AppEvent) -> Unit,
    onSmsResult: (Boolean) -> Unit,
    onRestorePick: (String) -> Unit,
): SettingsLaunchers {
    val context = LocalContext.current
    return SettingsLaunchers(
        notificationPermission =
            rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {},
        smsPermission =
            rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { result ->
                val granted = result.values.all { it }
                onSmsResult(granted)
                if (granted) {
                    onEvent(
                        if (SmsSource.VIA_MESSAGES) SettingsEvent.SetCaptureMessages(true)
                        else SettingsEvent.SetCaptureSms(true)
                    )
                }
            },
        folder =
            rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                uri?.let {
                    context.persist(it, write = true)
                    onEvent(BackupEvent.SetFolder(it.toString()))
                }
            },
        restore =
            rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                uri?.let { onRestorePick(it.toString()) }
            },
        exportCsv =
            rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
                uri ->
                uri?.let { onEvent(BackupEvent.ExportCsv(it.toString())) }
            },
        importCsv =
            rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                uri?.let { onEvent(BackupEvent.ImportCsv(it.toString())) }
            },
    )
}
