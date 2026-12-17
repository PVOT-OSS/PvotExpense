// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui

import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import org.prauga.expense.core.capture.QuickAddParser
import org.prauga.expense.core.capture.QuickEntry
import org.prauga.expense.core.capture.Rules
import org.prauga.expense.core.model.Account
import org.prauga.expense.core.model.CategoryKind
import org.prauga.expense.core.model.Rule
import org.prauga.expense.core.model.Transaction
import org.prauga.expense.core.model.TxSource
import org.prauga.expense.core.model.TxType

/** Turns a quick-add line into a transaction, matching #category and @account by name. */
internal fun AppState.resolveQuickAdd(text: String): Transaction? {
    val entry = QuickAddParser.parse(text, LocalDate.now(), base)
    val amount = entry.amountMinor
    val accounts = data.accounts.filter { !it.archived }
    val rule = Rules.match(entry.payee, data.rules)
    val from = accounts.from(entry, rule)
    if (amount == null || from == null) return null
    val to = if (entry.type == TxType.TRANSFER) accounts.byHint(entry.toAccountHint) else null
    return Transaction(
        type = if (entry.type == TxType.TRANSFER && to == null) TxType.EXPENSE else entry.type,
        source = TxSource.QUICK_ADD,
        occurredAt = occurredAt(entry.date),
        accountId = from.id,
        amountMinor = amount,
        currency = from.currency,
        categoryId = if (entry.type == TxType.TRANSFER) null else categoryFor(entry, rule),
        toAccountId = to?.id,
        toAmountMinor = to?.let { amount },
        payee = entry.payee,
    )
}

private fun List<Account>.byHint(hint: String?): Account? =
    hint?.lowercase(Locale.ROOT)?.let { h ->
        firstOrNull { it.name.lowercase(Locale.ROOT) == h }
            ?: firstOrNull { it.name.lowercase(Locale.ROOT).startsWith(h) }
            ?: firstOrNull { it.last4 == h }
    }

private fun List<Account>.from(entry: QuickEntry, rule: Rule?): Account? =
    byHint(entry.accountHint)
        ?: rule?.accountId?.let { id -> firstOrNull { it.id == id } }
        ?: firstOrNull { it.currency == entry.currency && it.spendable }
        ?: firstOrNull { it.spendable }
        ?: firstOrNull()

private fun AppState.categoryFor(entry: QuickEntry, rule: Rule?): String? {
    val kind = if (entry.type == TxType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
    val named =
        entry.categoryHint?.lowercase(Locale.ROOT)?.let { h ->
            val cats = data.categories.filter { it.kind == kind }
            cats.firstOrNull { it.name.lowercase(Locale.ROOT) == h }
                ?: cats.firstOrNull { it.name.lowercase(Locale.ROOT).startsWith(h) }
        }
    return named?.id ?: rule?.categoryId?.takeIf { id -> data.category(id)?.kind == kind }
}

private fun AppState.occurredAt(date: LocalDate): Long =
    if (date == LocalDate.now()) System.currentTimeMillis()
    else date.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
