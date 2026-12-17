// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prauga.pvot.designsystem.components.list.PvotLetterTile
import com.prauga.pvot.designsystem.components.list.PvotListRow
import java.time.Instant
import java.time.ZoneId
import org.prauga.expense.R
import org.prauga.expense.core.data.LedgerData
import org.prauga.expense.core.model.AccountType
import org.prauga.expense.core.model.Transaction
import org.prauga.expense.core.model.TxSource
import org.prauga.expense.core.model.TxStatus
import org.prauga.expense.core.model.TxType
import org.prauga.expense.ui.Formats
import org.prauga.expense.ui.money

@DrawableRes
fun AccountType.icon(): Int =
    when (this) {
        AccountType.CASH -> R.drawable.ic_cash
        AccountType.BANK -> R.drawable.ic_bank
        AccountType.WALLET -> R.drawable.ic_wallet
        AccountType.CARD -> R.drawable.ic_card
        AccountType.LOAN -> R.drawable.ic_loan
        AccountType.PERSON -> R.drawable.ic_user
    }

fun AccountType.label(): Int =
    when (this) {
        AccountType.CASH -> R.string.type_cash
        AccountType.BANK -> R.string.type_bank
        AccountType.WALLET -> R.string.type_wallet
        AccountType.CARD -> R.string.type_card
        AccountType.LOAN -> R.string.type_loan
        AccountType.PERSON -> R.string.type_person
    }

@Composable
fun IconTile(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    Box(
        modifier.size(40.dp).background(container, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun AmountText(tx: Transaction, modifier: Modifier = Modifier) {
    val color =
        when (tx.type) {
            TxType.INCOME -> MaterialTheme.colorScheme.primary
            TxType.TRANSFER -> MaterialTheme.colorScheme.onSurfaceVariant
            TxType.EXPENSE -> MaterialTheme.colorScheme.onSurface
        }
    val minor = if (tx.type == TxType.EXPENSE) -tx.amountMinor else tx.amountMinor
    Text(
        money(minor, tx.currency, signed = tx.type == TxType.INCOME),
        modifier = modifier,
        style = MaterialTheme.typography.titleMedium,
        color = color,
        maxLines = 1,
    )
}

/** A transaction as a list row: who, what category and account, and how much. */
@Composable
fun TxRow(
    tx: Transaction,
    data: LedgerData,
    zone: ZoneId,
    onClick: () -> Unit,
    showDate: Boolean = false,
) {
    val category = data.category(tx.categoryId)
    val account = data.account(tx.accountId)
    val title =
        when {
            tx.payee.isNotBlank() -> tx.payee
            tx.type == TxType.TRANSFER -> stringResource(R.string.transfer)
            category != null -> category.name
            else -> stringResource(R.string.no_category)
        }
    val details = buildList {
        if (tx.type == TxType.TRANSFER) {
            add("${account?.name.orEmpty()} → ${data.account(tx.toAccountId)?.name.orEmpty()}")
        } else {
            add(category?.name ?: stringResource(R.string.no_category))
            account?.let { add(it.name) }
        }
        if (showDate)
            add(Formats.shortDate(Instant.ofEpochMilli(tx.occurredAt).atZone(zone).toLocalDate()))
        else if (tx.source != TxSource.IMPORT) add(Formats.time(tx.occurredAt, zone))
    }
        .joinToString(" · ")
    PvotListRow(
        title = title,
        supportingText = details,
        leading = {
            when {
                tx.type == TxType.TRANSFER -> IconTile(R.drawable.ic_transfer)
                tx.status == TxStatus.PENDING ->
                    IconTile(
                        R.drawable.ic_inbox,
                        container = MaterialTheme.colorScheme.tertiaryContainer,
                        content = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                else -> PvotLetterTile(category?.name ?: title, colorKey = category?.id ?: title)
            }
        },
        trailing = { AmountText(tx) },
        onClick = onClick,
    )
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier) =
    CardCaption(text, modifier.padding(horizontal = 4.dp))

/** A caption inside a card, aligned with the card's other text. */
@Composable
fun CardCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = 4.dp, top = 8.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
fun SingleLine(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
