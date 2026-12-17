// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import org.prauga.expense.R
import org.prauga.expense.core.data.LedgerRepository
import org.prauga.expense.core.model.Checkpoint
import org.prauga.expense.core.model.Transaction
import org.prauga.expense.core.model.TxSource
import org.prauga.expense.core.model.TxType

/** Applies the user's edits to the ledger and reports them as snackbar messages. */
internal class LedgerActions(
    private val repository: LedgerRepository,
    private val scope: CoroutineScope,
    private val messages: MutableSharedFlow<Message>,
    private val state: () -> AppState,
) {
    private fun launch(block: suspend () -> Unit) {
        scope.launch { block() }
    }

    fun handle(event: TransactionEvent) {
        when (event) {
            is TransactionEvent.Save -> launch { repository.save(event.tx) }
            is TransactionEvent.Confirm -> launch { repository.confirm(event.tx) }
            TransactionEvent.ConfirmAll -> launch { repository.confirmAll() }
            is TransactionEvent.Delete ->
                launch {
                    repository.delete(event.tx)
                    messages.emit(
                        Message(
                            R.string.deleted,
                            undo = { launch { repository.restore(event.tx) } },
                        )
                    )
                }
            is TransactionEvent.QuickAdd -> quickAdd(event.text)
        }
    }

    fun handle(event: AccountEvent) {
        when (event) {
            is AccountEvent.Save -> launch { repository.save(event.account) }
            is AccountEvent.Delete -> launch { repository.delete(event.account) }
            is AccountEvent.Reconcile -> launch { reconcile(event) }
        }
    }

    fun handle(event: PlanEvent) {
        when (event) {
            is PlanEvent.SaveBudget -> launch { repository.save(event.budget) }
            is PlanEvent.DeleteBudget -> launch { repository.delete(event.budget) }
            is PlanEvent.SaveSchedule ->
                launch {
                    repository.save(event.schedule)
                    repository.postDue(LocalDate.now(), ZoneId.systemDefault())
                }
            is PlanEvent.DeleteSchedule -> launch { repository.delete(event.schedule) }
        }
    }

    fun handle(event: CategoryEvent) {
        when (event) {
            is CategoryEvent.Save -> launch { repository.save(event.category) }
            is CategoryEvent.Delete -> launch { repository.delete(event.category) }
        }
    }

    fun handle(event: RateEvent) {
        when (event) {
            is RateEvent.Save -> launch { repository.saveRate(event.currency, event.perBase) }
            is RateEvent.Delete -> launch { repository.deleteRate(event.currency) }
        }
    }

    private suspend fun reconcile(event: AccountEvent.Reconcile) {
        val account = event.account
        val now = System.currentTimeMillis()
        repository.save(
            Checkpoint(accountId = account.id, at = now, balanceMinor = event.reportedMinor)
        )
        val current = state().balances[account.id] ?: account.openingMinor
        val diff = event.reportedMinor - current
        if (!event.adjust || diff == 0L) return
        repository.save(
            Transaction(
                type = if (diff > 0) TxType.INCOME else TxType.EXPENSE,
                occurredAt = now,
                accountId = account.id,
                amountMinor = abs(diff),
                currency = account.currency,
                source = TxSource.ADJUSTMENT,
                payee = event.label,
            )
        )
    }

    private fun quickAdd(text: String) {
        val tx = state().resolveQuickAdd(text) ?: return
        launch { repository.save(tx) }
        messages.tryEmit(
            Message(
                R.string.added,
                listOf(Formats.money(tx.amountMinor, tx.currency)),
                undo = { launch { repository.delete(tx) } },
            )
        )
    }
}
