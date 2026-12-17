// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.prauga.expense.AppContainer

private const val STOP_TIMEOUT_MILLIS = 5_000L

class AppViewModel(private val c: AppContainer) : ViewModel() {
    val state: StateFlow<AppState> =
        combine(c.repository.data, c.settings.settings, ::deriveState)
            .flowOn(Dispatchers.Default)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                AppState(),
            )

    private val _messages = MutableSharedFlow<Message>(extraBufferCapacity = 4)
    val messages: SharedFlow<Message> = _messages

    private val ledger = LedgerActions(c.repository, viewModelScope, _messages) { state.value }
    private val settings = SettingsActions(c, viewModelScope, _messages)

    fun onEvent(event: AppEvent) {
        when (event) {
            is TransactionEvent -> ledger.handle(event)
            is AccountEvent -> ledger.handle(event)
            is PlanEvent -> ledger.handle(event)
            is CategoryEvent -> ledger.handle(event)
            is RateEvent -> ledger.handle(event)
            is SettingsEvent -> settings.handle(event)
            is BackupEvent -> settings.handle(event)
        }
    }

    fun shared(text: String) {
        viewModelScope.launch { c.capture.fromShare(text) }
    }
}
