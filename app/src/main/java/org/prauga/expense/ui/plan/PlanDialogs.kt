// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui.plan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.prauga.expense.core.model.Budget

/** Which budget the dialog edits; a [Budget] with an empty category id is a new one. */
class PlanDialogs {
    var budget by mutableStateOf<Budget?>(null)
}
