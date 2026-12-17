// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui

/** A snackbar line; with [count] set, [text] is a plurals resource. */
data class Message(
    val text: Int,
    val args: List<Any> = emptyList(),
    val undo: (() -> Unit)? = null,
    val count: Int? = null,
)
