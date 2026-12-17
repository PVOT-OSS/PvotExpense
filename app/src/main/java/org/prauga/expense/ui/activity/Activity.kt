// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui.activity

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.prauga.pvot.designsystem.components.PvotSegmentedControl
import com.prauga.pvot.designsystem.components.list.PvotListGroup
import com.prauga.pvot.designsystem.components.textfield.PvotTextField
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import org.prauga.expense.R
import org.prauga.expense.core.model.Transaction
import org.prauga.expense.core.model.TxStatus
import org.prauga.expense.core.model.TxType
import org.prauga.expense.ui.AppState
import org.prauga.expense.ui.Nav
import org.prauga.expense.ui.components.Caption
import org.prauga.expense.ui.components.TxRow
import org.prauga.expense.ui.dayLabel
import org.prauga.expense.ui.money

private const val MAX_DAYS = 120

private val ACTIVITY_TYPES = listOf(null, TxType.EXPENSE, TxType.INCOME, TxType.TRANSFER)

fun LazyListScope.activityContent(
    state: AppState,
    nav: Nav,
    filter: ActivityFilter,
    onFilter: (ActivityFilter) -> Unit,
) {
    filters(filter, onFilter)
    val txs = state.matching(filter)
    if (txs.isEmpty()) {
        item("empty") { Caption(stringResource(R.string.empty_activity)) }
        return
    }
    txs.groupBy { Instant.ofEpochMilli(it.occurredAt).atZone(state.zone).toLocalDate() }
        .entries
        .take(MAX_DAYS)
        .forEach { (day, items) ->
            item("d$day") {
                val spent =
                    items
                        .filter { it.type == TxType.EXPENSE }
                        .sumOf { state.fx.toBase(it.amountMinor, it.currency) }
                DayHeader(day, spent, state)
            }
            item("g$day") {
                PvotListGroup {
                    items.forEach { tx ->
                        item {
                            TxRow(tx, state.data, state.zone, onClick = { nav.transaction(tx.id) })
                        }
                    }
                }
            }
        }
}

private fun LazyListScope.filters(filter: ActivityFilter, onFilter: (ActivityFilter) -> Unit) {
    item("search") {
        PvotTextField(
            value = filter.query,
            onValueChange = { onFilter(filter.copy(query = it)) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.search_hint),
            leadingIcon = {
                Icon(painterResource(R.drawable.ic_search), contentDescription = null)
            },
            singleLine = true,
        )
    }
    item("type") {
        PvotSegmentedControl(
            options =
                listOf(
                    stringResource(R.string.filter_all),
                    stringResource(R.string.expense),
                    stringResource(R.string.income),
                    stringResource(R.string.transfer),
                ),
            selectedIndex = filter.type,
            onSelect = { onFilter(filter.copy(type = it)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun AppState.matching(filter: ActivityFilter): List<Transaction> {
    val q = filter.query.trim().lowercase(Locale.ROOT)
    val type = ACTIVITY_TYPES[filter.type]
    fun String?.has() = this?.lowercase(Locale.ROOT)?.contains(q) == true
    return data.transactions.filter { tx ->
        tx.status == TxStatus.CONFIRMED &&
            (type == null || tx.type == type) &&
            (q.isEmpty() ||
                tx.payee.has() ||
                tx.note.has() ||
                data.category(tx.categoryId)?.name.has() ||
                data.account(tx.accountId)?.name.has())
    }
}

@Composable
private fun DayHeader(day: LocalDate, spent: Long, state: AppState) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp)) {
        Text(
            dayLabel(day, state.today),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
        )
        if (spent > 0)
            Text(
                money(-spent, state.base),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
    }
}
