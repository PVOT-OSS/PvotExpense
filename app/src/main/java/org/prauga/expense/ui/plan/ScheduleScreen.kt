// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui.plan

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
import com.prauga.pvot.designsystem.components.PvotSegmentedControl
import com.prauga.pvot.designsystem.components.button.PvotButton
import com.prauga.pvot.designsystem.components.list.PvotListGroup
import com.prauga.pvot.designsystem.components.list.PvotSwitchRow
import com.prauga.pvot.designsystem.components.textfield.PvotTextField
import com.prauga.pvot.designsystem.navigation.PvotTopBarAction
import com.prauga.pvot.designsystem.theme.PvotSpacing
import java.time.LocalDate
import kotlinx.collections.immutable.toImmutableList
import org.prauga.expense.R
import org.prauga.expense.core.model.Account
import org.prauga.expense.core.model.CategoryKind
import org.prauga.expense.core.model.Frequency
import org.prauga.expense.core.model.Money
import org.prauga.expense.core.model.Schedule
import org.prauga.expense.core.model.TxType
import org.prauga.expense.ui.AppState
import org.prauga.expense.ui.Formats
import org.prauga.expense.ui.PlanEvent
import org.prauga.expense.ui.components.Choice
import org.prauga.expense.ui.components.DateDialog
import org.prauga.expense.ui.components.PickerField
import org.prauga.expense.ui.components.PickerSheet
import org.prauga.expense.ui.components.SubScreen
import org.prauga.expense.ui.components.icon

private const val DEFAULT_REMIND_DAYS = 2
private const val REMIND_DIGITS = 2

private enum class SchedulePicker {
    NONE,
    ACCOUNT,
    TO_ACCOUNT,
    CATEGORY,
}

@Composable
fun ScheduleScreen(
    id: String?,
    state: AppState,
    onEvent: (PlanEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val existing = remember(id) { state.data.schedules.firstOrNull { it.id == id } }
    val form = rememberSaveable(saver = ScheduleForm.Saver) { ScheduleForm.of(existing, state) }
    var picking by remember { mutableStateOf(SchedulePicker.NONE) }
    var pickingDate by remember { mutableStateOf(false) }
    val account = state.data.account(form.accountId)
    val minor = account?.let { Money.parse(form.amount, it.currency)?.minor }?.takeIf { it > 0 }

    SubScreen(
        title =
            stringResource(if (existing == null) R.string.add_schedule else R.string.edit_schedule),
        onBack = onBack,
        actions = {
            if (existing != null)
                PvotTopBarAction(
                    painterResource(R.drawable.ic_delete),
                    stringResource(R.string.delete),
                    onClick = {
                        onEvent(PlanEvent.DeleteSchedule(existing))
                        onBack()
                    },
                )
        },
        modifier = modifier,
    ) {
        scheduleFields(form, state, onPick = { picking = it }, onPickDate = { pickingDate = true })
        item {
            PvotButton(
                stringResource(R.string.save),
                enabled = minor != null && account != null && form.complete,
                onClick = {
                    if (account != null && minor != null) {
                        onEvent(PlanEvent.SaveSchedule(form.toSchedule(existing, account, minor)))
                        onBack()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = PvotSpacing.S),
            )
        }
    }
    SchedulePickers(form, state, picking, onDismiss = { picking = SchedulePicker.NONE })
    DateDialog(
        pickingDate,
        form.nextDue,
        onPick = { form.nextDue = it },
        onDismiss = { pickingDate = false },
    )
}

private fun LazyListScope.scheduleFields(
    form: ScheduleForm,
    state: AppState,
    onPick: (SchedulePicker) -> Unit,
    onPickDate: () -> Unit,
) {
    scheduleBasics(form)
    item { ScheduleTargets(form, state, onPick, onPickDate) }
    item {
        PvotSegmentedControl(
            listOf(
                stringResource(R.string.weekly),
                stringResource(R.string.monthly),
                stringResource(R.string.yearly),
            ),
            form.frequency.ordinal,
            { form.frequency = Frequency.entries[it] },
            Modifier.fillMaxWidth(),
        )
    }
    item {
        PvotTextField(
            form.remind,
            { form.remind = it.filter(Char::isDigit).take(REMIND_DIGITS) },
            label = stringResource(R.string.remind_days),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item {
        PvotListGroup {
            item {
                PvotSwitchRow(
                    title = stringResource(R.string.auto_confirm),
                    summary = stringResource(R.string.auto_confirm_summary),
                    checked = form.auto,
                    onCheckedChange = { form.auto = it },
                )
            }
        }
    }
}

private fun LazyListScope.scheduleBasics(form: ScheduleForm) {
    item {
        PvotSegmentedControl(
            listOf(
                stringResource(R.string.expense),
                stringResource(R.string.income),
                stringResource(R.string.transfer),
            ),
            form.type.ordinal,
            {
                form.type = TxType.entries[it]
                form.categoryId = null
            },
            Modifier.fillMaxWidth(),
        )
    }
    item {
        PvotTextField(
            form.payee,
            { form.payee = it },
            label = stringResource(R.string.payee),
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item {
        PvotTextField(
            form.amount,
            { form.amount = it },
            label = stringResource(R.string.amount),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ScheduleTargets(
    form: ScheduleForm,
    state: AppState,
    onPick: (SchedulePicker) -> Unit,
    onPickDate: () -> Unit,
) {
    val account = state.data.account(form.accountId)
    PvotListGroup {
        item {
            PickerField(
                stringResource(
                    if (form.type == TxType.TRANSFER) R.string.from_account else R.string.account
                ),
                account?.name ?: stringResource(R.string.none),
                icon = account?.type?.icon(),
                onClick = { onPick(SchedulePicker.ACCOUNT) },
            )
        }
        if (form.type == TxType.TRANSFER)
            item {
                PickerField(
                    stringResource(R.string.to_account),
                    state.data.account(form.toAccountId)?.name ?: stringResource(R.string.none),
                    onClick = { onPick(SchedulePicker.TO_ACCOUNT) },
                )
            }
        else
            item {
                PickerField(
                    stringResource(R.string.category),
                    state.data.category(form.categoryId)?.name
                        ?: stringResource(R.string.no_category),
                    icon = R.drawable.ic_category,
                    onClick = { onPick(SchedulePicker.CATEGORY) },
                )
            }
        item {
            PickerField(
                stringResource(R.string.next_due),
                Formats.date(form.nextDue),
                icon = R.drawable.ic_calendar,
                onClick = onPickDate,
            )
        }
    }
}

@Composable
private fun SchedulePickers(
    form: ScheduleForm,
    state: AppState,
    picking: SchedulePicker,
    onDismiss: () -> Unit,
) {
    val kind = if (form.type == TxType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
    val accountChoices =
        state.data.accounts
            .filter { !it.archived }
            .map { Choice(it.id, it.name, it.currency, it.type.icon()) }
            .toImmutableList()
    PickerSheet(
        picking == SchedulePicker.ACCOUNT,
        stringResource(R.string.account),
        accountChoices,
        onPick = { form.accountId = it },
        onDismiss = onDismiss,
    )
    PickerSheet(
        picking == SchedulePicker.TO_ACCOUNT,
        stringResource(R.string.to_account),
        accountChoices,
        onPick = { form.toAccountId = it },
        onDismiss = onDismiss,
    )
    PickerSheet(
        picking == SchedulePicker.CATEGORY,
        stringResource(R.string.category),
        state.data.categories
            .filter { it.kind == kind }
            .map { Choice<String?>(it.id, it.name) }
            .toImmutableList(),
        onPick = { form.categoryId = it },
        onDismiss = onDismiss,
    )
}

@Stable
private class ScheduleForm(
    type: TxType,
    accountId: String?,
    toAccountId: String?,
    categoryId: String?,
    amount: String,
    payee: String,
    frequency: Frequency,
    nextDue: LocalDate,
    remind: String,
    auto: Boolean,
) {
    var type by mutableStateOf(type)
    var accountId by mutableStateOf(accountId)
    var toAccountId by mutableStateOf(toAccountId)
    var categoryId by mutableStateOf(categoryId)
    var amount by mutableStateOf(amount)
    var payee by mutableStateOf(payee)
    var frequency by mutableStateOf(frequency)
    var nextDue by mutableStateOf(nextDue)
    var remind by mutableStateOf(remind)
    var auto by mutableStateOf(auto)

    /** Named, and a transfer goes to another account. */
    val complete: Boolean
        get() =
            payee.isNotBlank() &&
                (type != TxType.TRANSFER || (toAccountId != null && toAccountId != accountId))

    fun toSchedule(existing: Schedule?, account: Account, minor: Long): Schedule {
        val base =
            existing
                ?: Schedule(
                    type = type,
                    accountId = account.id,
                    amountMinor = minor,
                    currency = account.currency,
                    payee = payee,
                    nextDue = nextDue.toEpochDay(),
                )
        return base.copy(
            type = type,
            accountId = account.id,
            amountMinor = minor,
            currency = account.currency,
            categoryId = if (type == TxType.TRANSFER) null else categoryId,
            toAccountId = if (type == TxType.TRANSFER) toAccountId else null,
            payee = payee.trim(),
            frequency = frequency,
            nextDue = nextDue.toEpochDay(),
            remindDays = remind.toIntOrNull() ?: 0,
            autoConfirm = auto,
        )
    }

    companion object {
        fun of(existing: Schedule?, state: AppState): ScheduleForm {
            val fallback =
                state.data.accounts.firstOrNull { it.spendable }
                    ?: state.data.accounts.firstOrNull()
            return ScheduleForm(
                type = existing?.type ?: TxType.EXPENSE,
                accountId = existing?.accountId ?: fallback?.id,
                toAccountId = existing?.toAccountId,
                categoryId = existing?.categoryId,
                amount = existing?.let { Formats.plain(it.amountMinor, it.currency) }.orEmpty(),
                payee = existing?.payee.orEmpty(),
                frequency = existing?.frequency ?: Frequency.MONTHLY,
                nextDue =
                    existing?.let { LocalDate.ofEpochDay(it.nextDue) } ?: state.today.plusDays(1),
                remind = (existing?.remindDays ?: DEFAULT_REMIND_DAYS).toString(),
                auto = existing?.autoConfirm ?: false,
            )
        }

        val Saver: Saver<ScheduleForm, Any> =
            listSaver(
                save = {
                    listOf(
                        it.type,
                        it.accountId,
                        it.toAccountId,
                        it.categoryId,
                        it.amount,
                        it.payee,
                        it.frequency,
                        it.nextDue,
                        it.remind,
                        it.auto,
                    )
                },
                restore = { values ->
                    val v = values.iterator()
                    ScheduleForm(
                        type = v.next() as TxType,
                        accountId = v.next() as String?,
                        toAccountId = v.next() as String?,
                        categoryId = v.next() as String?,
                        amount = v.next() as String,
                        payee = v.next() as String,
                        frequency = v.next() as Frequency,
                        nextDue = v.next() as LocalDate,
                        remind = v.next() as String,
                        auto = v.next() as Boolean,
                    )
                },
            )
    }
}
