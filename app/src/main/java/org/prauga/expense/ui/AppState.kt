// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui

import java.time.LocalDate
import java.time.ZoneId
import org.prauga.expense.core.data.LedgerData
import org.prauga.expense.core.data.Settings
import org.prauga.expense.core.ledger.BudgetStatus
import org.prauga.expense.core.ledger.Converter
import org.prauga.expense.core.ledger.Period
import org.prauga.expense.core.ledger.SafeToSpend
import org.prauga.expense.core.ledger.Upcoming
import org.prauga.expense.core.ledger.balances
import org.prauga.expense.core.ledger.budgetStatus
import org.prauga.expense.core.ledger.netWorth
import org.prauga.expense.core.ledger.safeToSpend
import org.prauga.expense.core.ledger.upcoming

private const val UPCOMING_DAYS = 30L

data class AppState(
    val loaded: Boolean = false,
    val data: LedgerData = LedgerData(),
    val settings: Settings = Settings(baseCurrency = "INR"),
    val zone: ZoneId = ZoneId.systemDefault(),
    val today: LocalDate = LocalDate.now(),
    val balances: Map<String, Long> = emptyMap(),
    val safe: SafeToSpend? = null,
    val budgets: List<BudgetStatus> = emptyList(),
    val upcoming: List<Upcoming> = emptyList(),
    val netWorth: Long = 0,
    val period: Period = Period.containing(LocalDate.now(), 1),
) {
    val base: String
        get() = settings.baseCurrency

    val fx: Converter
        get() = data.converter(base)
}

internal fun deriveState(data: LedgerData, settings: Settings): AppState {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val fx = data.converter(settings.baseCurrency)
    val start = settings.monthStartDay
    val confirmed = data.confirmed
    val period = Period.containing(today, start)
    return AppState(
        loaded = true,
        data = data,
        settings = settings,
        zone = zone,
        today = today,
        balances = balances(data.accounts, confirmed),
        safe =
            safeToSpend(
                data.accounts,
                confirmed,
                data.schedules,
                data.budgets,
                today,
                start,
                zone,
                fx,
            ),
        budgets = budgetStatus(data.budgets, confirmed, period, start, zone, fx),
        upcoming = upcoming(data.schedules, today, today.plusDays(UPCOMING_DAYS)),
        netWorth = netWorth(data.accounts, confirmed, fx),
        period = period,
    )
}
