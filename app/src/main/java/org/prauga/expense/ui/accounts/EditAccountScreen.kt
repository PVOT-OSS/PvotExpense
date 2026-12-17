// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui.accounts

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.prauga.pvot.designsystem.components.PvotDialog
import com.prauga.pvot.designsystem.components.PvotDialogAction
import com.prauga.pvot.designsystem.components.PvotDialogActionStyle
import com.prauga.pvot.designsystem.components.button.PvotButton
import com.prauga.pvot.designsystem.components.list.PvotListGroup
import com.prauga.pvot.designsystem.components.list.PvotSwitchRow
import com.prauga.pvot.designsystem.components.textfield.PvotTextField
import com.prauga.pvot.designsystem.navigation.PvotTopBarAction
import com.prauga.pvot.designsystem.theme.PvotSpacing
import java.util.Currency
import java.util.Locale
import kotlinx.collections.immutable.toImmutableList
import org.prauga.expense.R
import org.prauga.expense.core.model.Account
import org.prauga.expense.core.model.AccountType
import org.prauga.expense.core.model.Money
import org.prauga.expense.ui.AccountEvent
import org.prauga.expense.ui.AppState
import org.prauga.expense.ui.Formats
import org.prauga.expense.ui.components.Choice
import org.prauga.expense.ui.components.PickerField
import org.prauga.expense.ui.components.PickerSheet
import org.prauga.expense.ui.components.SubScreen
import org.prauga.expense.ui.components.icon
import org.prauga.expense.ui.components.label

private const val CURRENCY_CODE_LENGTH = 3
private const val LAST4_LENGTH = 4
private const val DAY_DIGITS = 2
private const val LAST_DAY_OF_MONTH = 31

@Composable
fun EditAccountScreen(
    id: String?,
    state: AppState,
    onEvent: (AccountEvent) -> Unit,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val existing = remember(id) { state.data.account(id) }
    val form = rememberSaveable(saver = AccountForm.Saver) { AccountForm.of(existing, state.base) }
    var pickingType by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    SubScreen(
        title =
            stringResource(if (existing == null) R.string.add_account else R.string.edit_account),
        onBack = onBack,
        actions = {
            if (existing != null)
                PvotTopBarAction(
                    painterResource(R.drawable.ic_delete),
                    stringResource(R.string.delete),
                    onClick = { confirmDelete = true },
                )
        },
        modifier = modifier,
    ) {
        accountFields(form, canArchive = existing != null, onPickType = { pickingType = true })
        item {
            PvotButton(
                stringResource(R.string.save),
                enabled = form.name.isNotBlank() && form.validCurrency,
                onClick = {
                    onEvent(AccountEvent.Save(form.toAccount(existing)))
                    onBack()
                },
                modifier = Modifier.fillMaxWidth().padding(top = PvotSpacing.S),
            )
        }
    }
    PickerSheet(
        pickingType,
        stringResource(R.string.account_type),
        AccountType.entries
            .map { Choice(it, stringResource(it.label()), icon = it.icon()) }
            .toImmutableList(),
        onPick = { form.type = it },
        onDismiss = { pickingType = false },
    )
    DeleteAccountDialog(
        visible = confirmDelete,
        onConfirm = {
            existing?.let { onEvent(AccountEvent.Delete(it)) }
            confirmDelete = false
            onDelete()
        },
        onDismiss = { confirmDelete = false },
    )
}

@Composable
private fun DeleteAccountDialog(visible: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    PvotDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.delete_account_title),
        message = stringResource(R.string.delete_account_message),
        destructive = true,
    ) {
        PvotDialogAction(
            stringResource(R.string.delete),
            onClick = onConfirm,
            style = PvotDialogActionStyle.Destructive,
        )
        PvotDialogAction(stringResource(R.string.cancel), onClick = onDismiss)
    }
}

private fun LazyListScope.accountFields(
    form: AccountForm,
    canArchive: Boolean,
    onPickType: () -> Unit,
) {
    item {
        PvotTextField(
            form.name,
            { form.name = it },
            label = stringResource(R.string.account_name),
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item {
        PvotListGroup {
            item {
                PickerField(
                    stringResource(R.string.account_type),
                    stringResource(form.type.label()),
                    icon = form.type.icon(),
                    onClick = onPickType,
                )
            }
        }
    }
    item {
        PvotTextField(
            form.currency,
            { form.currency = it.uppercase(Locale.ROOT).take(CURRENCY_CODE_LENGTH) },
            label = stringResource(R.string.currency),
            supportingText = if (form.validCurrency) Formats.currencyName(form.currency) else null,
            isError = !form.validCurrency,
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item { DecimalField(form.opening, { form.opening = it }, R.string.opening_balance) }
    if (form.type in CARD_LIKE) item { Last4Field(form) }
    if (form.type == AccountType.CARD) cardFields(form)
    if (canArchive)
        item {
            PvotListGroup {
                item {
                    PvotSwitchRow(
                        title = stringResource(R.string.archived),
                        checked = form.archived,
                        onCheckedChange = { form.archived = it },
                    )
                }
            }
        }
}

private fun LazyListScope.cardFields(form: AccountForm) {
    item { DecimalField(form.limit, { form.limit = it }, R.string.credit_limit) }
    item { DayField(form.statementDay, { form.statementDay = it }, R.string.statement_day) }
    item { DayField(form.dueDay, { form.dueDay = it }, R.string.due_day) }
}

@Composable
private fun Last4Field(form: AccountForm) {
    PvotTextField(
        form.last4,
        { form.last4 = it.filter(Char::isDigit).take(LAST4_LENGTH) },
        label = stringResource(R.string.last4),
        supportingText = stringResource(R.string.last4_summary),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

private val CARD_LIKE = setOf(AccountType.BANK, AccountType.CARD, AccountType.WALLET)

@Composable
private fun DecimalField(value: String, onValue: (String) -> Unit, @StringRes label: Int) {
    PvotTextField(
        value,
        onValue,
        label = stringResource(label),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun DayField(value: String, onValue: (String) -> Unit, @StringRes label: Int) {
    PvotTextField(
        value,
        { onValue(it.filter(Char::isDigit).take(DAY_DIGITS)) },
        label = stringResource(label),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Stable
private class AccountForm(
    name: String,
    type: AccountType,
    currency: String,
    opening: String,
    last4: String,
    dueDay: String,
    statementDay: String,
    limit: String,
    archived: Boolean,
) {
    var name by mutableStateOf(name)
    var type by mutableStateOf(type)
    var currency by mutableStateOf(currency)
    var opening by mutableStateOf(opening)
    var last4 by mutableStateOf(last4)
    var dueDay by mutableStateOf(dueDay)
    var statementDay by mutableStateOf(statementDay)
    var limit by mutableStateOf(limit)
    var archived by mutableStateOf(archived)

    val validCurrency: Boolean
        get() = runCatching { Currency.getInstance(currency.uppercase(Locale.ROOT)) }.isSuccess

    fun toAccount(existing: Account?): Account {
        val code = currency.uppercase(Locale.ROOT)
        val base = existing ?: Account(name = name, type = type, currency = code)
        return base.copy(
            name = name.trim(),
            type = type,
            currency = code,
            openingMinor = Money.parse(opening.replace("−", "-"), code)?.minor ?: 0,
            last4 = last4.ifBlank { null },
            dueDay = dueDay.toIntOrNull()?.coerceIn(1, LAST_DAY_OF_MONTH),
            statementDay = statementDay.toIntOrNull()?.coerceIn(1, LAST_DAY_OF_MONTH),
            limitMinor = Money.parse(limit, code)?.minor,
            archived = archived,
        )
    }

    companion object {
        fun of(existing: Account?, baseCurrency: String) =
            AccountForm(
                name = existing?.name.orEmpty(),
                type = existing?.type ?: AccountType.BANK,
                currency = existing?.currency ?: baseCurrency,
                opening =
                    existing
                        ?.let {
                            if (it.openingMinor != 0L) Formats.plain(it.openingMinor, it.currency)
                            else ""
                        }
                        .orEmpty(),
                last4 = existing?.last4.orEmpty(),
                dueDay = existing?.dueDay?.toString().orEmpty(),
                statementDay = existing?.statementDay?.toString().orEmpty(),
                limit =
                    existing?.limitMinor?.let { Formats.plain(it, existing.currency) }.orEmpty(),
                archived = existing?.archived ?: false,
            )

        val Saver: Saver<AccountForm, Any> =
            listSaver(
                save = {
                    listOf(
                        it.name,
                        it.type,
                        it.currency,
                        it.opening,
                        it.last4,
                        it.dueDay,
                        it.statementDay,
                        it.limit,
                        it.archived,
                    )
                },
                restore = { values ->
                    val v = values.iterator()
                    AccountForm(
                        name = v.next() as String,
                        type = v.next() as AccountType,
                        currency = v.next() as String,
                        opening = v.next() as String,
                        last4 = v.next() as String,
                        dueDay = v.next() as String,
                        statementDay = v.next() as String,
                        limit = v.next() as String,
                        archived = v.next() as Boolean,
                    )
                },
            )
    }
}
