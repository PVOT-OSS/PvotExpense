// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui.settings

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.prauga.pvot.designsystem.components.PvotDialog
import com.prauga.pvot.designsystem.components.PvotDialogAction
import com.prauga.pvot.designsystem.components.PvotDialogActionStyle
import com.prauga.pvot.designsystem.components.textfield.PvotTextField
import kotlinx.collections.immutable.toImmutableList
import org.prauga.expense.R
import org.prauga.expense.core.ledger.Period
import org.prauga.expense.ui.AppEvent
import org.prauga.expense.ui.BackupEvent
import org.prauga.expense.ui.Formats
import org.prauga.expense.ui.SettingsEvent
import org.prauga.expense.ui.components.Choice
import org.prauga.expense.ui.components.PickerSheet

internal enum class SettingsPicker {
    NONE,
    CURRENCY,
    MONTH_START,
}

/** The settings screen's dialogs and sheets, and what they act on. */
@Stable
internal class SettingsDialogs {
    var disclosure by mutableStateOf(false)
    var picker by mutableStateOf(SettingsPicker.NONE)
    var passphraseFor by mutableStateOf<String?>(null)
    var restoreUri by mutableStateOf<String?>(null)
    var confirmRestore by mutableStateOf(false)
}

@Composable
internal fun SettingsDialogsHost(
    dialogs: SettingsDialogs,
    baseCurrency: String,
    onEvent: (AppEvent) -> Unit,
    launchers: SettingsLaunchers,
) {
    val context = LocalContext.current
    PvotDialog(
        visible = dialogs.disclosure,
        onDismissRequest = { dialogs.disclosure = false },
        title = stringResource(R.string.notification_access_title),
        message = stringResource(R.string.notification_access_message),
    ) {
        PvotDialogAction(
            stringResource(R.string.open_settings),
            onClick = {
                dialogs.disclosure = false
                onEvent(SettingsEvent.SetCaptureNotifications(true))
                launchers.askNotifications()
                context.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            style = PvotDialogActionStyle.Primary,
        )
        PvotDialogAction(
            stringResource(R.string.cancel),
            onClick = { dialogs.disclosure = false },
        )
    }
    SettingsPickers(dialogs, baseCurrency, onEvent)
    PassphraseDialog(
        visible = dialogs.passphraseFor != null,
        onDismiss = { dialogs.passphraseFor = null },
        onDone = { pass ->
            val uri = dialogs.restoreUri
            onEvent(
                if (uri != null) BackupEvent.Restore(uri, pass) else BackupEvent.SetPassphrase(pass)
            )
            dialogs.restoreUri = null
            dialogs.passphraseFor = null
        },
        requireLength = dialogs.restoreUri == null,
    )
    RestoreDialog(dialogs)
}

@Composable
private fun SettingsPickers(
    dialogs: SettingsDialogs,
    baseCurrency: String,
    onEvent: (AppEvent) -> Unit,
) {
    PickerSheet(
        dialogs.picker == SettingsPicker.CURRENCY,
        stringResource(R.string.base_currency),
        (listOf(baseCurrency) + CURRENCIES)
            .distinct()
            .map { Choice(it, it, Formats.currencyName(it)) }
            .toImmutableList(),
        onPick = { onEvent(SettingsEvent.SetBaseCurrency(it)) },
        onDismiss = { dialogs.picker = SettingsPicker.NONE },
    )
    PickerSheet(
        dialogs.picker == SettingsPicker.MONTH_START,
        stringResource(R.string.month_start),
        (1..Period.LAST_START_DAY)
            .map { Choice(it, stringResource(R.string.month_start_value, it)) }
            .toImmutableList(),
        onPick = { onEvent(SettingsEvent.SetMonthStartDay(it)) },
        onDismiss = { dialogs.picker = SettingsPicker.NONE },
    )
}

@Composable
private fun RestoreDialog(dialogs: SettingsDialogs) {
    val cancel = {
        dialogs.confirmRestore = false
        dialogs.restoreUri = null
    }
    PvotDialog(
        visible = dialogs.confirmRestore,
        onDismissRequest = cancel,
        title = stringResource(R.string.restore_title),
        message = stringResource(R.string.restore_message),
        destructive = true,
    ) {
        PvotDialogAction(
            stringResource(R.string.restore),
            onClick = {
                dialogs.confirmRestore = false
                dialogs.passphraseFor = dialogs.restoreUri
            },
            style = PvotDialogActionStyle.Destructive,
        )
        PvotDialogAction(stringResource(R.string.cancel), onClick = cancel)
    }
}

private const val MIN_PASSPHRASE_LENGTH = 8

@Composable
private fun PassphraseDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onDone: (CharArray) -> Unit,
    requireLength: Boolean,
) {
    var text by remember { mutableStateOf("") }
    LaunchedEffect(visible) { if (!visible) text = "" }
    val ok = if (requireLength) text.length >= MIN_PASSPHRASE_LENGTH else text.isNotEmpty()
    PvotDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.passphrase),
        content = {
            PvotTextField(
                text,
                { text = it },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                supportingText =
                    if (requireLength) stringResource(R.string.passphrase_short) else null,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        PvotDialogAction(
            stringResource(R.string.done),
            onClick = { onDone(text.toCharArray()) },
            style = PvotDialogActionStyle.Primary,
            enabled = ok,
        )
        PvotDialogAction(stringResource(R.string.cancel), onClick = onDismiss)
    }
}
