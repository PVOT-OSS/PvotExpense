// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import org.prauga.expense.AppContainer
import org.prauga.expense.R

/** Applies settings, capture and backup choices, reporting results as snackbar messages. */
internal class SettingsActions(
    private val c: AppContainer,
    private val scope: CoroutineScope,
    private val messages: MutableSharedFlow<Message>,
) {
    fun handle(event: SettingsEvent) {
        scope.launch {
            val settings = c.settings
            when (event) {
                is SettingsEvent.SetBaseCurrency -> settings.setBaseCurrency(event.code)
                is SettingsEvent.SetMonthStartDay -> settings.setMonthStartDay(event.day)
                is SettingsEvent.SetLock -> settings.setLock(event.on)
                is SettingsEvent.SetHideAmounts -> settings.setHideAmounts(event.on)
                is SettingsEvent.SetSecureScreen -> settings.setSecureScreen(event.on)
                is SettingsEvent.SetCaptureNotifications ->
                    settings.setCaptureNotifications(event.on)
                is SettingsEvent.SetCaptureSms -> settings.setCaptureSms(event.on)
                is SettingsEvent.SetCaptureMessages -> {
                    settings.setCaptureMessages(event.on)
                    if (event.on) c.capture.pullFromMessages()
                }
                is SettingsEvent.Onboard -> {
                    settings.setBaseCurrency(event.currency)
                    settings.setOnboarded()
                }
            }
        }
    }

    fun handle(event: BackupEvent) {
        scope.launch {
            when (event) {
                BackupEvent.ImportSms -> {
                    val n = c.capture.importSmsHistory()
                    messages.emit(Message(R.plurals.imported_sms, listOf(n), count = n))
                }
                is BackupEvent.SetFolder -> c.settings.setBackupUri(event.uri)
                is BackupEvent.SetPassphrase -> c.settings.setPassphrase(event.passphrase)
                BackupEvent.BackUpNow ->
                    messages.emit(
                        c.backups
                            .backUp()
                            .fold(
                                { Message(R.string.backup_done) },
                                { Message(R.string.backup_failed, listOf(it.message.orEmpty())) },
                            )
                    )
                is BackupEvent.Restore ->
                    messages.emit(c.backups.restore(event.uri, event.passphrase))
                is BackupEvent.ExportCsv -> messages.emit(c.backups.exportCsv(event.uri))
                is BackupEvent.ImportCsv -> messages.emit(c.backups.importCsv(event.uri))
            }
        }
    }
}
