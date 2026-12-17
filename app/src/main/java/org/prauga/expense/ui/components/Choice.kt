// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui.components

import androidx.annotation.DrawableRes

data class Choice<T>(
    val value: T,
    val label: String,
    val subtitle: String? = null,
    @DrawableRes val icon: Int? = null,
)
