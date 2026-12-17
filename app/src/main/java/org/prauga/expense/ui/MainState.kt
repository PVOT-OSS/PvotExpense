// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.prauga.expense.ui.activity.ActivityFilter
import org.prauga.expense.ui.insights.InsightsState
import org.prauga.expense.ui.plan.PlanDialogs

/** What the main tabs remember while the app runs: filters, the insights period, open dialogs. */
@Stable
class MainState {
    var activity by mutableStateOf(ActivityFilter())
    var insights by mutableStateOf(InsightsState())
    val plan = PlanDialogs()
}

@Composable fun rememberMainState(): MainState = remember { MainState() }
