// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui.tx

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.LocalTime
import org.prauga.expense.R
import org.prauga.expense.core.model.Account
import org.prauga.expense.core.model.CategoryKind
import org.prauga.expense.core.model.Money
import org.prauga.expense.core.model.Transaction
import org.prauga.expense.core.model.TxSource
import org.prauga.expense.core.model.TxStatus
import org.prauga.expense.core.model.TxType
import org.prauga.expense.ui.AppState
import org.prauga.expense.ui.Formats

/** The transaction editor's fields, kept across configuration changes. */
@Stable
internal class TxForm(
    type: TxType,
    accountId: String?,
    toAccountId: String?,
    amount: String,
    toAmount: String,
    categoryId: String?,
    payee: String,
    note: String,
    date: LocalDate,
) {
    var type by mutableStateOf(type)
    var accountId by mutableStateOf(accountId)
    var toAccountId by mutableStateOf(toAccountId)
    var amount by mutableStateOf(amount)
    var toAmount by mutableStateOf(toAmount)
    var categoryId by mutableStateOf(categoryId)
    var payee by mutableStateOf(payee)
    var note by mutableStateOf(note)
    var date by mutableStateOf(date)
    var error by mutableStateOf<Int?>(null)

    fun setType(type: TxType, state: AppState) {
        this.type = type
        val kind = if (type == TxType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
        if (state.data.category(categoryId)?.kind != kind) categoryId = null
    }

    fun crossCurrency(state: AppState): Boolean {
        val account = state.data.account(accountId)
        val toAccount = state.data.account(toAccountId)
        return type == TxType.TRANSFER &&
            toAccount != null &&
            account != null &&
            toAccount.currency != account.currency
    }

    /** The edited transaction, or null with [error] set when the fields don't make one. */
    fun toTransaction(
        state: AppState,
        existing: Transaction?,
        start: Transaction?,
        originalDate: LocalDate?,
    ): Transaction? {
        val acc = state.data.account(accountId)
        val minor = acc?.let { Money.parse(amount, it.currency)?.minor?.takeIf { m -> m > 0 } }
        val toAccount = state.data.account(toAccountId)
        val problem = acc?.let { problem(minor, it, toAccount) }
        if (problem != null) error = problem
        if (acc == null || minor == null || problem != null) return null
        val time = occurredAt(state, start, originalDate)
        val base =
            existing
                ?: Transaction(
                    type = type,
                    occurredAt = time,
                    accountId = acc.id,
                    amountMinor = minor,
                    currency = acc.currency,
                    source = TxSource.MANUAL,
                )
        return base.copy(
            type = type,
            status = TxStatus.CONFIRMED,
            occurredAt = time,
            accountId = acc.id,
            amountMinor = minor,
            currency = acc.currency,
            categoryId = if (type == TxType.TRANSFER) null else categoryId,
            toAccountId = if (type == TxType.TRANSFER) toAccount?.id else null,
            toAmountMinor = toMinor(state, toAccount, minor),
            payee = payee.trim(),
            note = note.trim(),
        )
    }

    private fun problem(minor: Long?, acc: Account, toAccount: Account?): Int? =
        when {
            minor == null -> R.string.amount_invalid
            type == TxType.TRANSFER && (toAccount == null || toAccount.id == acc.id) ->
                R.string.transfer_same
            else -> null
        }

    private fun occurredAt(state: AppState, start: Transaction?, originalDate: LocalDate?): Long =
        when {
            start != null && date == originalDate -> start.occurredAt
            date == state.today -> System.currentTimeMillis()
            else -> date.atTime(LocalTime.NOON).atZone(state.zone).toInstant().toEpochMilli()
        }

    private fun toMinor(state: AppState, toAccount: Account?, minor: Long): Long? =
        when {
            type != TxType.TRANSFER -> null
            crossCurrency(state) && toAccount != null ->
                Money.parse(toAmount, toAccount.currency)?.minor ?: minor
            else -> minor
        }

    companion object {
        fun of(
            start: Transaction?,
            accounts: List<Account>,
            state: AppState,
            date: LocalDate,
        ): TxForm {
            val fallback = accounts.firstOrNull { it.spendable } ?: accounts.firstOrNull()
            val toAccount = state.data.account(start?.toAccountId)
            return TxForm(
                type = start?.type ?: TxType.EXPENSE,
                accountId = start?.accountId ?: fallback?.id,
                toAccountId = start?.toAccountId,
                amount = start?.let { Formats.plain(it.amountMinor, it.currency) }.orEmpty(),
                toAmount =
                    start
                        ?.toAmountMinor
                        ?.let { m -> Formats.plain(m, toAccount?.currency ?: "INR") }
                        .orEmpty(),
                categoryId = start?.categoryId,
                payee = start?.payee.orEmpty(),
                note = start?.note.orEmpty(),
                date = date,
            )
        }

        val Saver: Saver<TxForm, Any> =
            listSaver(
                save = {
                    listOf(
                        it.type,
                        it.accountId,
                        it.toAccountId,
                        it.amount,
                        it.toAmount,
                        it.categoryId,
                        it.payee,
                        it.note,
                        it.date,
                    )
                },
                restore = { values ->
                    val v = values.iterator()
                    TxForm(
                        type = v.next() as TxType,
                        accountId = v.next() as String?,
                        toAccountId = v.next() as String?,
                        amount = v.next() as String,
                        toAmount = v.next() as String,
                        categoryId = v.next() as String?,
                        payee = v.next() as String,
                        note = v.next() as String,
                        date = v.next() as LocalDate,
                    )
                },
            )
    }
}
