// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui.settings

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.prauga.pvot.designsystem.components.list.PvotListGroup
import com.prauga.pvot.designsystem.components.list.PvotListGroupScope
import com.prauga.pvot.designsystem.components.list.PvotPreferenceRow
import com.prauga.pvot.designsystem.components.list.PvotSwitchRow
import org.prauga.expense.R
import org.prauga.expense.capture.SmsSource
import org.prauga.expense.core.data.Settings
import org.prauga.expense.ui.AppEvent
import org.prauga.expense.ui.AppState
import org.prauga.expense.ui.BackupEvent
import org.prauga.expense.ui.Formats
import org.prauga.expense.ui.Nav
import org.prauga.expense.ui.SettingsEvent
import org.prauga.expense.ui.components.SubScreen

val CURRENCIES =
    listOf(
        "INR",
        "USD",
        "EUR",
        "GBP",
        "AED",
        "SGD",
        "AUD",
        "CAD",
        "JPY",
        "CHF",
        "CNY",
        "SAR",
        "QAR",
        "KWD",
        "NZD",
        "ZAR",
        "BDT",
        "LKR",
        "NPR",
        "PKR",
        "MYR",
        "THB",
        "IDR",
        "PHP",
        "HKD",
        "KRW",
        "SEK",
        "NOK",
        "DKK",
        "BRL",
        "MXN",
    )

@Composable
fun SettingsScreen(
    state: AppState,
    onEvent: (AppEvent) -> Unit,
    nav: Nav,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val s = state.settings
    var listener by remember { mutableStateOf(listenerEnabled(context)) }
    var smsGranted by remember { mutableStateOf(granted(context, SmsSource.PERMISSIONS)) }
    LifecycleResumeEffect(Unit) {
        listener = listenerEnabled(context)
        smsGranted = granted(context, SmsSource.PERMISSIONS)
        if (s.captureNotifications && !listener)
            onEvent(SettingsEvent.SetCaptureNotifications(false))
        onPauseOrDispose {}
    }
    val dialogs = remember { SettingsDialogs() }
    val launchers =
        rememberSettingsLaunchers(
            onEvent,
            onSmsResult = { smsGranted = it },
            onRestorePick = {
                dialogs.restoreUri = it
                dialogs.confirmRestore = true
            },
        )

    SubScreen(
        stringResource(R.string.settings),
        nav::back,
        verticalArrangement = Arrangement.spacedBy(SECTION_GAP),
        modifier = modifier,
    ) {
        general(s, nav, dialogs)
        capture(
            CaptureState(s, listener, smsGranted, SmsSource.available(context)),
            onEvent,
            launchers,
            onDisclose = { dialogs.disclosure = true },
        )
        privacy(s, onEvent)
        backup(s, onEvent, launchers, onPassphrase = { dialogs.passphraseFor = "" })
        data(launchers)
        item {
            PvotListGroup {
                item {
                    PvotPreferenceRow(
                        stringResource(R.string.about),
                        onClick = nav::about,
                        icon = { Icon(painterResource(R.drawable.ic_info), null) },
                    )
                }
            }
        }
    }
    SettingsDialogsHost(dialogs, s.baseCurrency, onEvent, launchers)
}

private val SECTION_GAP = 20.dp

private fun LazyListScope.general(s: Settings, nav: Nav, dialogs: SettingsDialogs) {
    item {
        PvotListGroup(title = stringResource(R.string.general)) {
            item {
                PvotPreferenceRow(
                    stringResource(R.string.base_currency),
                    onClick = { dialogs.picker = SettingsPicker.CURRENCY },
                    value = s.baseCurrency,
                    summary = Formats.currencyName(s.baseCurrency),
                )
            }
            item {
                PvotPreferenceRow(
                    stringResource(R.string.month_start),
                    onClick = { dialogs.picker = SettingsPicker.MONTH_START },
                    value = stringResource(R.string.month_start_value, s.monthStartDay),
                )
            }
            item {
                PvotPreferenceRow(
                    stringResource(R.string.accounts),
                    onClick = nav::accounts,
                    icon = { Icon(painterResource(R.drawable.ic_wallet), null) },
                )
            }
            item {
                PvotPreferenceRow(
                    stringResource(R.string.categories),
                    onClick = nav::categories,
                    icon = { Icon(painterResource(R.drawable.ic_category), null) },
                )
            }
            item {
                PvotPreferenceRow(
                    stringResource(R.string.exchange_rates),
                    onClick = nav::rates,
                    icon = { Icon(painterResource(R.drawable.ic_coins), null) },
                )
            }
        }
    }
}

/** Whether each capture source is on, allowed and present. */
private data class CaptureState(
    val settings: Settings,
    val listener: Boolean,
    val smsGranted: Boolean,
    val messagesAvailable: Boolean,
)

private fun LazyListScope.capture(
    c: CaptureState,
    onEvent: (AppEvent) -> Unit,
    launchers: SettingsLaunchers,
    onDisclose: () -> Unit,
) {
    val s = c.settings
    item {
        PvotListGroup(title = stringResource(R.string.capture)) {
            item {
                PvotSwitchRow(
                    title = stringResource(R.string.capture_notifications),
                    summary = stringResource(R.string.capture_notifications_summary),
                    checked = s.captureNotifications && c.listener,
                    onCheckedChange = { on ->
                        if (!on) onEvent(SettingsEvent.SetCaptureNotifications(false))
                        else if (c.listener) {
                            onEvent(SettingsEvent.SetCaptureNotifications(true))
                            launchers.askNotifications()
                        } else onDisclose()
                    },
                    icon = { Icon(painterResource(R.drawable.ic_bell), null) },
                )
            }
            if (SmsSource.VIA_MESSAGES) messagesRow(c, onEvent, launchers)
            else smsRows(c, onEvent, launchers)
        }
    }
}

private fun PvotListGroupScope.messagesRow(
    c: CaptureState,
    onEvent: (AppEvent) -> Unit,
    launchers: SettingsLaunchers,
) {
    item {
        PvotSwitchRow(
            title = stringResource(R.string.capture_messages),
            summary =
                stringResource(
                    if (c.messagesAvailable) R.string.capture_messages_summary
                    else R.string.capture_messages_missing
                ),
            checked = c.settings.captureMessages && c.smsGranted,
            enabled = c.messagesAvailable,
            onCheckedChange = { on ->
                if (!on) onEvent(SettingsEvent.SetCaptureMessages(false))
                else if (c.smsGranted) onEvent(SettingsEvent.SetCaptureMessages(true))
                else launchers.smsPermission.launch(SmsSource.PERMISSIONS)
            },
            icon = { Icon(painterResource(R.drawable.ic_message), null) },
        )
    }
}

private fun PvotListGroupScope.smsRows(
    c: CaptureState,
    onEvent: (AppEvent) -> Unit,
    launchers: SettingsLaunchers,
) {
    item {
        PvotSwitchRow(
            title = stringResource(R.string.capture_sms),
            summary = stringResource(R.string.capture_sms_summary),
            checked = c.settings.captureSms && c.smsGranted,
            onCheckedChange = { on ->
                if (!on) onEvent(SettingsEvent.SetCaptureSms(false))
                else if (c.smsGranted) onEvent(SettingsEvent.SetCaptureSms(true))
                else launchers.smsPermission.launch(SmsSource.PERMISSIONS)
            },
            icon = { Icon(painterResource(R.drawable.ic_message), null) },
        )
    }
    if (c.settings.captureSms && c.smsGranted)
        item {
            PvotPreferenceRow(
                stringResource(R.string.import_sms),
                onClick = { onEvent(BackupEvent.ImportSms) },
                summary = stringResource(R.string.import_sms_summary),
            )
        }
}

private fun LazyListScope.privacy(s: Settings, onEvent: (AppEvent) -> Unit) {
    item {
        PvotListGroup(title = stringResource(R.string.privacy)) {
            item {
                PvotSwitchRow(
                    stringResource(R.string.lock),
                    s.lock,
                    { onEvent(SettingsEvent.SetLock(it)) },
                    summary = stringResource(R.string.lock_summary),
                    icon = { Icon(painterResource(R.drawable.ic_lock), null) },
                )
            }
            item {
                PvotSwitchRow(
                    stringResource(R.string.hide_amounts),
                    s.hideAmounts,
                    { onEvent(SettingsEvent.SetHideAmounts(it)) },
                    summary = stringResource(R.string.hide_amounts_summary),
                    icon = { Icon(painterResource(R.drawable.ic_eye_off), null) },
                )
            }
            item {
                PvotSwitchRow(
                    stringResource(R.string.secure_screen),
                    s.secureScreen,
                    { onEvent(SettingsEvent.SetSecureScreen(it)) },
                    summary = stringResource(R.string.secure_screen_summary),
                    icon = { Icon(painterResource(R.drawable.ic_shield), null) },
                )
            }
            item {
                PvotPreferenceRow(
                    stringResource(R.string.encrypted),
                    onClick = {},
                    summary = stringResource(R.string.encrypted_summary),
                    showChevron = false,
                )
            }
        }
    }
}

private fun LazyListScope.backup(
    s: Settings,
    onEvent: (AppEvent) -> Unit,
    launchers: SettingsLaunchers,
    onPassphrase: () -> Unit,
) {
    item {
        PvotListGroup(title = stringResource(R.string.backup)) {
            item {
                PvotPreferenceRow(
                    stringResource(R.string.backup_folder),
                    onClick = { launchers.folder.launch(null) },
                    summary =
                        s.backupUri?.let { Uri.decode(it).substringAfterLast(':').ifEmpty { it } }
                            ?: stringResource(R.string.backup_folder_none),
                    icon = { Icon(painterResource(R.drawable.ic_backup), null) },
                )
            }
            item {
                PvotPreferenceRow(
                    stringResource(R.string.backup_passphrase),
                    onClick = onPassphrase,
                    summary = stringResource(R.string.backup_passphrase_summary),
                    value =
                        if (s.hasPassphrase) stringResource(R.string.backup_passphrase_set)
                        else null,
                )
            }
            item {
                PvotPreferenceRow(
                    stringResource(R.string.backup_now),
                    onClick = { onEvent(BackupEvent.BackUpNow) },
                    enabled = s.backupUri != null && s.hasPassphrase,
                    summary =
                        if (s.lastBackupAt > 0)
                            stringResource(R.string.backup_last, Formats.relative(s.lastBackupAt))
                        else stringResource(R.string.backup_never),
                    showChevron = false,
                )
            }
            item {
                PvotPreferenceRow(
                    stringResource(R.string.restore),
                    onClick = { launchers.restore.launch(arrayOf("*/*")) },
                    icon = { Icon(painterResource(R.drawable.ic_restore), null) },
                )
            }
        }
    }
}

private fun LazyListScope.data(launchers: SettingsLaunchers) {
    item {
        PvotListGroup(title = stringResource(R.string.data)) {
            item {
                PvotPreferenceRow(
                    stringResource(R.string.export_csv),
                    onClick = { launchers.exportCsv.launch("ledger.csv") },
                    icon = { Icon(painterResource(R.drawable.ic_download), null) },
                )
            }
            item {
                PvotPreferenceRow(
                    stringResource(R.string.import_csv),
                    onClick = {
                        launchers.importCsv.launch(
                            arrayOf("text/*", "application/csv", "application/vnd.ms-excel")
                        )
                    },
                    summary = stringResource(R.string.import_csv_summary),
                    icon = { Icon(painterResource(R.drawable.ic_upload), null) },
                )
            }
        }
    }
}
