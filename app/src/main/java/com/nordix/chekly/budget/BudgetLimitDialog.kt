package com.nordix.chekly.budget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.nordix.chekly.R
import com.nordix.chekly.core.R as CoreR
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.ui.receipt.categoryLabel
import com.nordix.chekly.ui.theme.CheklyDimens
import java.text.NumberFormat

@Composable
internal fun BudgetLimitDialog(editor: BudgetLimitEditor, onAction: (BudgetAction) -> Unit) {
    val categoryName = categoryLabel(editor.category)
    val error = when (editor.errorRes) {
        null -> null
        R.string.budget_invalid_amount -> stringResource(
            R.string.budget_invalid_amount,
            NumberFormat.getIntegerInstance().format(MAX_MONTHLY_LIMIT_RUB)
        )
        else -> stringResource(editor.errorRes)
    }

    AlertDialog(
        onDismissRequest = { onAction(BudgetAction.CloseEditor) },
        title = { Text(stringResource(CoreR.string.history_budget_month)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)) {
                if (editor.canSelectCategory) {
                    BudgetCategoryMenu(categoryName, enabled = !editor.isSaving, onAction = onAction)
                } else {
                    Text(categoryName)
                }
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = editor.amount,
                    onValueChange = { onAction(BudgetAction.ChangeAmount(it)) },
                    label = { Text(stringResource(R.string.budget_limit_amount)) },
                    singleLine = true,
                    enabled = !editor.isSaving,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                if (editor.canRemove) {
                    TextButton(
                        onClick = { onAction(BudgetAction.RemoveLimit) },
                        enabled = !editor.isSaving
                    ) {
                        Text(stringResource(R.string.budget_remove_limit))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onAction(BudgetAction.SaveLimit) }, enabled = !editor.isSaving) {
                Text(stringResource(if (editor.isSaving) R.string.budget_saving else R.string.button_save))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(BudgetAction.CloseEditor) }, enabled = !editor.isSaving) {
                Text(stringResource(CoreR.string.button_cancel))
            }
        }
    )
}

@Composable
private fun BudgetCategoryMenu(categoryName: String, enabled: Boolean, onAction: (BudgetAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }, enabled = enabled) {
            Text(stringResource(R.string.budget_choose_category, categoryName))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ReceiptCategory.entries.forEach { category ->
                DropdownMenuItem(
                    text = { Text(categoryLabel(category)) },
                    onClick = {
                        expanded = false
                        onAction(BudgetAction.SelectCategory(category))
                    }
                )
            }
        }
    }
}
