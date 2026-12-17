// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui

import org.prauga.expense.R

enum class Tab(val icon: Int, val label: Int) {
    HOME(R.drawable.ic_home, R.string.tab_home),
    ACTIVITY(R.drawable.ic_list, R.string.tab_activity),
    PLAN(R.drawable.ic_target, R.string.tab_plan),
    INSIGHTS(R.drawable.ic_chart, R.string.tab_insights),
}
