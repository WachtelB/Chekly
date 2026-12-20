package com.nordix.chekly.history.list.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nordix.chekly.feature.history.R
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.ui.theme.CheklyDimens

@Composable
internal fun HistorySortMenu(
    sortOrder: ReceiptSortOrder,
    onSortOrderChange: (ReceiptSortOrder) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedButton(onClick = { expanded = true }) {
            Text(
                text = stringResource(R.string.history_sort_order, stringResource(sortOrder.labelRes)),
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                modifier = Modifier.padding(start = CheklyDimens.SpacingXSmall)
            )
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ReceiptSortOrder.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.labelRes)) },
                    onClick = {
                        expanded = false
                        onSortOrderChange(option)
                    }
                )
            }
        }
    }
}

private val ReceiptSortOrder.labelRes: Int
    get() = when (this) {
        ReceiptSortOrder.BY_DATE_DESC -> R.string.history_sort_newest
        ReceiptSortOrder.BY_AMOUNT_DESC -> R.string.history_sort_most_expensive
        ReceiptSortOrder.BY_AMOUNT_ASC -> R.string.history_sort_least_expensive
    }
