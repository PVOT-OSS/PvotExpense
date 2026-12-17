// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui

import org.prauga.expense.core.model.Account
import org.prauga.expense.core.model.Budget
import org.prauga.expense.core.model.Category
import org.prauga.expense.core.model.Schedule
import org.prauga.expense.core.model.Transaction

sealed interface AppEvent

sealed interface TransactionEvent : AppEvent {
    data class Save(val tx: Transaction) : TransactionEvent

    data class Delete(val tx: Transaction) : TransactionEvent

    data class Confirm(val tx: Transaction) : TransactionEvent

    data object ConfirmAll : TransactionEvent

    data class QuickAdd(val text: String) : TransactionEvent
}

sealed interface AccountEvent : AppEvent {
    data class Save(val account: Account) : AccountEvent

    data class Delete(val account: Account) : AccountEvent

    /** Records the bank's figure, and with [adjust] books the difference so the balances match. */
    data class Reconcile(
        val account: Account,
        val reportedMinor: Long,
        val adjust: Boolean,
        val label: String,
    ) : AccountEvent
}

sealed interface PlanEvent : AppEvent {
    data class SaveBudget(val budget: Budget) : PlanEvent

    data class DeleteBudget(val budget: Budget) : PlanEvent

    data class SaveSchedule(val schedule: Schedule) : PlanEvent

    data class DeleteSchedule(val schedule: Schedule) : PlanEvent
}

sealed interface CategoryEvent : AppEvent {
    data class Save(val category: Category) : CategoryEvent

    data class Delete(val category: Category) : CategoryEvent
}

sealed interface RateEvent : AppEvent {
    data class Save(val currency: String, val perBase: String) : RateEvent

    data class Delete(val currency: String) : RateEvent
}

sealed interface SettingsEvent : AppEvent {
    data class SetBaseCurrency(val code: String) : SettingsEvent

    data class SetMonthStartDay(val day: Int) : SettingsEvent

    data class SetLock(val on: Boolean) : SettingsEvent

    data class SetHideAmounts(val on: Boolean) : SettingsEvent

    data class SetSecureScreen(val on: Boolean) : SettingsEvent

    data class SetCaptureNotifications(val on: Boolean) : SettingsEvent

    data class SetCaptureSms(val on: Boolean) : SettingsEvent

    data class SetCaptureMessages(val on: Boolean) : SettingsEvent

    data class Onboard(val currency: String) : SettingsEvent
}

sealed interface BackupEvent : AppEvent {
    data object ImportSms : BackupEvent

    data class SetFolder(val uri: String) : BackupEvent

    class SetPassphrase(val passphrase: CharArray) : BackupEvent

    data object BackUpNow : BackupEvent

    class Restore(val uri: String, val passphrase: CharArray) : BackupEvent

    data class ExportCsv(val uri: String) : BackupEvent

    data class ImportCsv(val uri: String) : BackupEvent
}
