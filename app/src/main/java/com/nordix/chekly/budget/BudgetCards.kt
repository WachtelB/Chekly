package com.nordix.chekly.budget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nordix.chekly.R
import com.nordix.chekly.data.model.budget.MonthlyBudgetLimits
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.main.colorForCategory
import com.nordix.chekly.ui.receipt.categoryLabel
import com.nordix.chekly.ui.theme.CheklyDimens
import java.text.NumberFormat

@Composable
internal fun BudgetSummaryCard(spent: Long, limits: MonthlyBudgetLimits) {
    val totalLimit = limits.totalLimitRub
    val overLimit = spent > totalLimit
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(CheklyDimens.CardPadding),
            verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)
        ) {
            Text(stringResource(R.string.budget_spent), style = MaterialTheme.typography.titleMedium)
            val amount = if (limits.byCategory.isEmpty()) {
                stringResource(R.string.formatted_amount_rub, formatAmount(spent))
            } else {
                stringResource(R.string.budget_amount_out_of, formatAmount(spent), formatAmount(totalLimit))
            }
            Text(amount, style = MaterialTheme.typography.headlineSmall)
            if (limits.byCategory.isNotEmpty()) {
                LinearProgressIndicator(
                    progress = { budgetProgress(spent, totalLimit) },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (overLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (overLimit) {
                        stringResource(R.string.budget_over_limit, formatAmount(spent - totalLimit))
                    } else {
                        stringResource(R.string.budget_remaining, formatAmount(totalLimit - spent))
                    },
                    color = if (overLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun CategoryBudgetRow(category: ReceiptCategory, spent: Long, limit: Long?, onEdit: (() -> Unit)?) {
    val name = categoryLabel(category)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = CheklyDimens.SpacingSmall),
        horizontalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingMedium)
    ) {
        Surface(
            modifier = Modifier.size(CheklyDimens.IconBoxSize),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                val icon = when (category) {
                    ReceiptCategory.GROCERIES -> Icons.Default.ShoppingCart
                    ReceiptCategory.TRANSPORT -> Icons.Default.DirectionsCar
                    ReceiptCategory.CAFES -> Icons.Default.Restaurant
                    ReceiptCategory.ENTERTAINMENT -> Icons.Default.ConfirmationNumber
                    ReceiptCategory.OTHER -> Icons.AutoMirrored.Filled.ReceiptLong
                }
                Icon(icon, contentDescription = null)
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingXSmall)
        ) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            if (limit == null) {
                Text(stringResource(R.string.formatted_amount_rub, formatAmount(spent)))
                Text(
                    text = stringResource(R.string.budget_limit_not_set),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(stringResource(R.string.budget_category_amounts, formatAmount(spent), formatAmount(limit)))
                LinearProgressIndicator(
                    progress = { budgetProgress(spent, limit) },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (spent > limit) MaterialTheme.colorScheme.error else colorForCategory(category.storedName)
                )
            }
        }
        onEdit?.let {
            IconButton(onClick = it) {
                Icon(Icons.Default.Edit, stringResource(R.string.budget_edit_category, name))
            }
        }
    }
}

private fun formatAmount(amount: Long): String = NumberFormat.getIntegerInstance().format(amount)

private fun budgetProgress(spent: Long, limit: Long): Float = when {
    limit > 0L -> (spent.toFloat() / limit).coerceIn(0f, 1f)
    spent > 0L -> 1f
    else -> 0f
}
