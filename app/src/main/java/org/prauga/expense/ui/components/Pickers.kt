// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.prauga.pvot.designsystem.components.PvotBottomSheet
import com.prauga.pvot.designsystem.components.PvotSheetItem
import com.prauga.pvot.designsystem.components.button.PvotButton
import com.prauga.pvot.designsystem.components.button.PvotButtonStyle
import com.prauga.pvot.designsystem.components.list.PvotListRow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.collections.immutable.ImmutableList
import org.prauga.expense.R

@Composable
fun <T> PickerSheet(
    visible: Boolean,
    title: String,
    choices: ImmutableList<Choice<T>>,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PvotBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = title,
    ) {
        Column(Modifier.padding(bottom = 16.dp)) {
            choices.forEach { c ->
                PvotSheetItem(
                    title = c.label,
                    subtitle = c.subtitle,
                    icon = c.icon?.let { { Icon(painterResource(it), contentDescription = null) } },
                    onClick = {
                        onPick(c.value)
                        onDismiss()
                    },
                )
            }
        }
    }
}

/** A field-like row that opens a picker. */
@Composable
fun PickerField(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
) {
    PvotListRow(
        title = value,
        modifier = modifier,
        supportingText = label,
        leading = icon?.let { { Icon(painterResource(it), contentDescription = null) } },
        trailing = { Icon(painterResource(R.drawable.ic_chevron_down), contentDescription = null) },
        onClick = onClick,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(
    visible: Boolean,
    date: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    val state =
        rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            PvotButton(
                text = stringResource(R.string.done),
                onClick = {
                    state.selectedDateMillis?.let {
                        onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    onDismiss()
                },
                style = PvotButtonStyle.Text,
            )
        },
        dismissButton = {
            PvotButton(
                text = stringResource(R.string.cancel),
                onClick = onDismiss,
                style = PvotButtonStyle.Text,
            )
        },
    ) {
        DatePicker(state)
    }
}
