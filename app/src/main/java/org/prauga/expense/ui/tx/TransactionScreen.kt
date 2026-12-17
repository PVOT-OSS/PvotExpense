// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui.tx

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.prauga.pvot.designsystem.components.PvotCard
import com.prauga.pvot.designsystem.components.PvotSegmentedControl
import com.prauga.pvot.designsystem.components.button.PvotButton
import com.prauga.pvot.designsystem.components.list.PvotListGroup
import com.prauga.pvot.designsystem.components.textfield.PvotTextField
import com.prauga.pvot.designsystem.navigation.PvotTopBarAction
import com.prauga.pvot.designsystem.theme.PvotSpacing
import java.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import org.prauga.expense.R
import org.prauga.expense.core.model.Account
import org.prauga.expense.core.model.CategoryKind
import org.prauga.expense.core.model.Transaction
import org.prauga.expense.core.model.TxSource
import org.prauga.expense.core.model.TxStatus
import org.prauga.expense.core.model.TxType
import org.prauga.expense.ui.AppState
import org.prauga.expense.ui.Formats
import org.prauga.expense.ui.TransactionEvent
import org.prauga.expense.ui.components.Caption
import org.prauga.expense.ui.components.Choice
import org.prauga.expense.ui.components.DateDialog
import org.prauga.expense.ui.components.PickerField
import org.prauga.expense.ui.components.PickerSheet
import org.prauga.expense.ui.components.SubScreen
import org.prauga.expense.ui.components.icon
import org.prauga.expense.ui.components.label

private enum class Picker {
    ACCOUNT,
    TO_ACCOUNT,
    CATEGORY,
}

@Composable
fun TransactionScreen(
    id: String?,
    draft: Transaction?,
    state: AppState,
    onEvent: (TransactionEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val existing = remember(id) { state.data.transactions.firstOrNull { it.id == id } }
    val start = existing ?: draft
    val accounts =
        state.data.accounts.filter {
            !it.archived || it.id == existing?.accountId || it.id == existing?.toAccountId
        }
    val originalDate = start?.let {
        Instant.ofEpochMilli(it.occurredAt).atZone(state.zone).toLocalDate()
    }
    val form =
        rememberSaveable(saver = TxForm.Saver) {
            TxForm.of(start, accounts, state, originalDate ?: state.today)
        }
    var picker by remember { mutableStateOf<Picker?>(null) }
    var pickingDate by remember { mutableStateOf(false) }

    SubScreen(
        title = stringResource(titleOf(existing)),
        onBack = onBack,
        actions = {
            if (existing != null) {
                PvotTopBarAction(
                    painterResource(R.drawable.ic_delete),
                    stringResource(R.string.delete),
                    onClick = {
                        onEvent(TransactionEvent.Delete(existing))
                        onBack()
                    },
                )
            }
        },
        modifier = modifier,
    ) {
        txFields(form, state, onPick = { picker = it }, onPickDate = { pickingDate = true })
        if (form.error == R.string.transfer_same)
            item { Caption(stringResource(R.string.transfer_same)) }
        item {
            SaveButton(existing?.status == TxStatus.PENDING) {
                val tx = form.toTransaction(state, existing, start, originalDate)
                if (tx != null) {
                    onEvent(TransactionEvent.Save(tx))
                    onBack()
                }
            }
        }
        existing?.raw?.let { raw -> item { RawCard(existing.source, raw) } }
    }
    TxPickers(form, state, accounts.toImmutableList(), picker, onDismiss = { picker = null })
    DateDialog(
        pickingDate,
        form.date,
        onPick = { form.date = it },
        onDismiss = { pickingDate = false },
    )
}

private fun titleOf(existing: Transaction?): Int =
    when {
        existing == null -> R.string.new_transaction
        existing.status == TxStatus.PENDING -> R.string.review_transaction
        else -> R.string.edit_transaction
    }

private fun LazyListScope.txFields(
    form: TxForm,
    state: AppState,
    onPick: (Picker) -> Unit,
    onPickDate: () -> Unit,
) {
    val account = state.data.account(form.accountId)
    val toAccount = state.data.account(form.toAccountId)
    item {
        PvotSegmentedControl(
            options =
                listOf(
                    stringResource(R.string.expense),
                    stringResource(R.string.income),
                    stringResource(R.string.transfer),
                ),
            selectedIndex = form.type.ordinal,
            onSelect = { form.setType(TxType.entries[it], state) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item {
        PvotTextField(
            value = form.amount,
            onValueChange = {
                form.amount = it
                form.error = null
            },
            label = stringResource(R.string.amount) + (account?.let { " (${it.currency})" } ?: ""),
            singleLine = true,
            isError = form.error == R.string.amount_invalid,
            supportingText = form.error?.let { stringResource(it) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item { TxTargets(form, state, onPick, onPickDate) }
    if (form.crossCurrency(state) && toAccount != null) {
        item {
            PvotTextField(
                value = form.toAmount,
                onValueChange = { form.toAmount = it },
                label = stringResource(R.string.amount_received) + " (${toAccount.currency})",
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    payeeAndNote(form)
}

private fun LazyListScope.payeeAndNote(form: TxForm) {
    item {
        PvotTextField(
            value = form.payee,
            onValueChange = { form.payee = it },
            label = stringResource(R.string.payee),
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item {
        PvotTextField(
            value = form.note,
            onValueChange = { form.note = it },
            label = stringResource(R.string.note),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TxTargets(
    form: TxForm,
    state: AppState,
    onPick: (Picker) -> Unit,
    onPickDate: () -> Unit,
) {
    val account = state.data.account(form.accountId)
    val toAccount = state.data.account(form.toAccountId)
    PvotListGroup {
        item {
            PickerField(
                stringResource(
                    if (form.type == TxType.TRANSFER) R.string.from_account else R.string.account
                ),
                account?.name ?: stringResource(R.string.none),
                icon = account?.type?.icon(),
                onClick = { onPick(Picker.ACCOUNT) },
            )
        }
        if (form.type == TxType.TRANSFER) {
            item {
                PickerField(
                    stringResource(R.string.to_account),
                    toAccount?.name ?: stringResource(R.string.none),
                    icon = toAccount?.type?.icon(),
                    onClick = { onPick(Picker.TO_ACCOUNT) },
                )
            }
        } else {
            item {
                PickerField(
                    stringResource(R.string.category),
                    state.data.category(form.categoryId)?.name
                        ?: stringResource(R.string.no_category),
                    icon = R.drawable.ic_category,
                    onClick = { onPick(Picker.CATEGORY) },
                )
            }
        }
        item {
            PickerField(
                stringResource(R.string.date),
                Formats.date(form.date),
                icon = R.drawable.ic_calendar,
                onClick = onPickDate,
            )
        }
    }
}

@Composable
private fun SaveButton(pending: Boolean, onClick: () -> Unit) {
    PvotButton(
        text = stringResource(if (pending) R.string.save_confirm else R.string.save),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(top = PvotSpacing.S),
    )
}

@Composable
private fun RawCard(source: TxSource, raw: String) {
    PvotCard(Modifier.fillMaxWidth()) {
        val from =
            stringResource(
                when (source) {
                    TxSource.SMS -> R.string.source_sms
                    TxSource.NOTIFICATION -> R.string.source_notification
                    TxSource.RECURRING -> R.string.source_recurring
                    else -> R.string.source_share
                }
            )
        Caption(
            stringResource(R.string.captured_from, from),
            Modifier.padding(start = PvotSpacing.L, top = PvotSpacing.L, end = PvotSpacing.L),
        )
        Text(raw, Modifier.padding(PvotSpacing.L), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TxPickers(
    form: TxForm,
    state: AppState,
    accounts: ImmutableList<Account>,
    picker: Picker?,
    onDismiss: () -> Unit,
) {
    val kind = if (form.type == TxType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
    val accountChoices =
        accounts
            .map {
                Choice(
                    it.id,
                    it.name,
                    "${stringResource(it.type.label())} · ${it.currency}",
                    it.type.icon(),
                )
            }
            .toImmutableList()
    PickerSheet(
        picker == Picker.ACCOUNT,
        stringResource(R.string.account),
        accountChoices,
        onPick = { form.accountId = it },
        onDismiss = onDismiss,
    )
    PickerSheet(
        picker == Picker.TO_ACCOUNT,
        stringResource(R.string.to_account),
        accountChoices,
        onPick = {
            form.toAccountId = it
            form.error = null
        },
        onDismiss = onDismiss,
    )
    PickerSheet(
        picker == Picker.CATEGORY,
        stringResource(R.string.category),
        (state.data.categories.filter { it.kind == kind }.map { Choice<String?>(it.id, it.name) } +
                Choice<String?>(null, stringResource(R.string.no_category)))
            .toImmutableList(),
        onPick = { form.categoryId = it },
        onDismiss = onDismiss,
    )
}
