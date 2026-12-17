// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.prauga.pvot.designsystem.components.PvotSnackbarHost
import com.prauga.pvot.designsystem.components.button.PvotButton
import com.prauga.pvot.designsystem.components.button.PvotButtonStyle
import com.prauga.pvot.designsystem.theme.PvotSpacing
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import org.prauga.expense.R
import org.prauga.expense.core.model.Transaction
import org.prauga.expense.ui.accounts.AccountScreen
import org.prauga.expense.ui.accounts.AccountsScreen
import org.prauga.expense.ui.accounts.EditAccountScreen
import org.prauga.expense.ui.components.Choice
import org.prauga.expense.ui.components.PickerSheet
import org.prauga.expense.ui.plan.BudgetDialog
import org.prauga.expense.ui.plan.ScheduleScreen
import org.prauga.expense.ui.settings.AboutScreen
import org.prauga.expense.ui.settings.CURRENCIES
import org.prauga.expense.ui.settings.CategoriesScreen
import org.prauga.expense.ui.settings.RatesScreen
import org.prauga.expense.ui.settings.SettingsScreen
import org.prauga.expense.ui.tx.InboxScreen
import org.prauga.expense.ui.tx.QuickAddSheet
import org.prauga.expense.ui.tx.TransactionScreen

@Serializable data object MainKey : NavKey

@Serializable data class TxKey(val id: String?, val draft: Transaction? = null) : NavKey

@Serializable data object InboxKey : NavKey

@Serializable data object AccountsKey : NavKey

@Serializable data class AccountKey(val id: String) : NavKey

@Serializable data class EditAccountKey(val id: String?) : NavKey

@Serializable data object CategoriesKey : NavKey

@Serializable data class ScheduleKey(val id: String?) : NavKey

@Serializable data object SettingsKey : NavKey

@Serializable data object RatesKey : NavKey

@Serializable data object AboutKey : NavKey

/** What the launching intent asked for: a quick add, the inbox or the plan. */
enum class Launch {
    NONE,
    QUICK_ADD,
    INBOX,
    PLAN,
}

private val SNACKBAR_CLEARANCE = 96.dp

@Composable
fun LedgerApp(
    vm: AppViewModel,
    launch: StateFlow<Launch>,
    onLaunchConsume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    when {
        !state.loaded -> Unit
        !state.settings.onboarded ->
            Onboarding(
                state.settings.baseCurrency,
                onStart = { vm.onEvent(SettingsEvent.Onboard(it)) },
                modifier = modifier,
            )
        else ->
            LedgerNavigation(
                state,
                vm.messages,
                launch,
                onLaunchConsume,
                onEvent = vm::onEvent,
                modifier = modifier,
            )
    }
}

@Composable
private fun LedgerNavigation(
    state: AppState,
    messages: SharedFlow<Message>,
    launch: StateFlow<Launch>,
    onLaunchConsume: () -> Unit,
    onEvent: (AppEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val backStack = rememberNavBackStack(MainKey)
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var quickAdd by rememberSaveable { mutableStateOf(false) }
    val main = rememberMainState()
    val nav = remember(backStack) { BackStackNav(backStack) }
    LaunchRequests(
        launch,
        onQuickAdd = { quickAdd = true },
        onInbox = { if (backStack.lastOrNull() != InboxKey) backStack.add(InboxKey) },
        onPlan = { tab = Tab.PLAN },
        onLaunchConsume = onLaunchConsume,
    )

    CompositionLocalProvider(LocalHideAmounts provides state.settings.hideAmounts) {
        Box(modifier.fillMaxSize()) {
            NavDisplay(
                backStack = backStack,
                onBack = { backStack.removeLastOrNull() },
                entryDecorators =
                    listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                entryProvider =
                    entryProvider {
                        entry<MainKey> {
                            MainScreen(
                                state,
                                nav,
                                tab,
                                { tab = it },
                                { quickAdd = true },
                                main,
                                onEvent,
                            )
                        }
                        subScreens(state, nav, onEvent) { backStack.popDeletedAccount() }
                    },
            )
            LedgerSnackbar(
                messages,
                Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = SNACKBAR_CLEARANCE),
            )
        }
        QuickAddSheet(
            quickAdd,
            state,
            onEvent,
            onDismiss = { quickAdd = false },
            onDetails = { draft ->
                quickAdd = false
                backStack.add(TxKey(null, draft))
            },
        )
        BudgetDialog(main.plan, state, onEvent)
    }
}

private fun EntryProviderScope<NavKey>.subScreens(
    state: AppState,
    nav: Nav,
    onEvent: (AppEvent) -> Unit,
    onAccountDelete: () -> Unit,
) {
    entry<TxKey> { k -> TransactionScreen(k.id, k.draft, state, onEvent, nav::back) }
    entry<InboxKey> { InboxScreen(state, onEvent, onOpen = nav::transaction, onBack = nav::back) }
    entry<AccountsKey> { AccountsScreen(state, nav) }
    entry<AccountKey> { k -> AccountScreen(k.id, state, onEvent, nav) }
    entry<EditAccountKey> { k ->
        EditAccountScreen(k.id, state, onEvent, onBack = nav::back, onDelete = onAccountDelete)
    }
    entry<CategoriesKey> { CategoriesScreen(state, onEvent, nav::back) }
    entry<ScheduleKey> { k -> ScheduleScreen(k.id, state, onEvent, nav::back) }
    entry<SettingsKey> { SettingsScreen(state, onEvent, nav) }
    entry<RatesKey> { RatesScreen(state, onEvent, nav::back) }
    entry<AboutKey> { AboutScreen(nav::back) }
}

/** Leaves the account editor, and the deleted account's screen under it. */
private fun NavBackStack<NavKey>.popDeletedAccount() {
    removeLastOrNull()
    if (lastOrNull() is AccountKey) removeLastOrNull()
}

@Composable
private fun LaunchRequests(
    launch: StateFlow<Launch>,
    onQuickAdd: () -> Unit,
    onInbox: () -> Unit,
    onPlan: () -> Unit,
    onLaunchConsume: () -> Unit,
) {
    val pendingLaunch by launch.collectAsStateWithLifecycle()
    LaunchedEffect(pendingLaunch) {
        when (pendingLaunch) {
            Launch.QUICK_ADD -> onQuickAdd()
            Launch.INBOX -> onInbox()
            Launch.PLAN -> onPlan()
            Launch.NONE -> return@LaunchedEffect
        }
        onLaunchConsume()
    }
}

@Composable
private fun LedgerSnackbar(messages: SharedFlow<Message>, modifier: Modifier = Modifier) {
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(Unit) {
        messages.collect { m ->
            val text =
                m.count?.let { resources.getQuantityString(m.text, it, *m.args.toTypedArray()) }
                    ?: resources.getString(m.text, *m.args.toTypedArray())
            val result =
                snackbar.showSnackbar(
                    text,
                    actionLabel = m.undo?.let { resources.getString(R.string.undo) },
                    duration = SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) m.undo?.invoke()
        }
    }
    PvotSnackbarHost(snackbar, modifier)
}

private class BackStackNav(private val backStack: NavBackStack<NavKey>) : Nav {
    override fun back() {
        backStack.removeLastOrNull()
    }

    override fun transaction(id: String?) {
        backStack.add(TxKey(id))
    }

    override fun inbox() {
        backStack.add(InboxKey)
    }

    override fun accounts() {
        backStack.add(AccountsKey)
    }

    override fun account(id: String) {
        backStack.add(AccountKey(id))
    }

    override fun editAccount(id: String?) {
        backStack.add(EditAccountKey(id))
    }

    override fun categories() {
        backStack.add(CategoriesKey)
    }

    override fun schedule(id: String?) {
        backStack.add(ScheduleKey(id))
    }

    override fun settings() {
        backStack.add(SettingsKey)
    }

    override fun rates() {
        backStack.add(RatesKey)
    }

    override fun about() {
        backStack.add(AboutKey)
    }
}

@Composable
private fun Onboarding(
    initialCurrency: String,
    onStart: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var currency by rememberSaveable { mutableStateOf(initialCurrency) }
    var picking by remember { mutableStateOf(false) }
    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(PvotSpacing.L),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PvotSpacing.L)) {
            Text(
                stringResource(R.string.welcome),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                stringResource(R.string.welcome_text),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PvotButton(
                "${stringResource(R.string.base_currency)}: $currency",
                onClick = { picking = true },
                style = PvotButtonStyle.Tonal,
            )
            PvotButton(
                stringResource(R.string.get_started),
                onClick = { onStart(currency) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    PickerSheet(
        picking,
        stringResource(R.string.base_currency),
        (listOf(currency) + CURRENCIES)
            .distinct()
            .map { Choice(it, it, Formats.currencyName(it)) }
            .toImmutableList(),
        onPick = { currency = it },
        onDismiss = { picking = false },
    )
}

@Composable
fun LockScreen(onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { onUnlock() }
    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(PvotSpacing.L),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PvotSpacing.L),
        ) {
            Text(
                stringResource(R.string.locked),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            PvotButton(stringResource(R.string.unlock), onClick = onUnlock)
        }
    }
}
