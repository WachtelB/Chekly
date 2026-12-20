package com.nordix.chekly.history.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nordix.chekly.R
import com.nordix.chekly.data.MonthlyBudgetLimits
import com.nordix.chekly.data.ReceiptCategory
import com.nordix.chekly.ui.theme.CheklyDimens
import java.text.NumberFormat

@Composable
internal fun BudgetLimitsCard(
    totalSpentRub: Long,
    limits: MonthlyBudgetLimits?,
    @StringRes limitsErrorRes: Int?,
    selectedCategory: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (limitsErrorRes != null) {
        Card(
            modifier = modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        ) {
            Column(modifier = Modifier.padding(CheklyDimens.SpacingMedium)) {
                Text(
                    text = stringResource(limitsErrorRes),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                TextButton(
                    onClick = onRetry,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Text(stringResource(R.string.history_refresh_limits))
                }
            }
        }
        return
    }
    if (limits == null) return

    val category = selectedCategory?.let(ReceiptCategory::fromStoredName)
    val limitRub = if (selectedCategory == null) {
        limits.totalLimitRub
    } else {
        category?.let { limits.byCategory[it] }
    }
    val title = if (selectedCategory == null) {
        stringResource(R.string.history_budget_month)
    } else {
        val name = category?.let { stringResource(it.nameRes) } ?: selectedCategory
        stringResource(R.string.history_budget_category, name)
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(CheklyDimens.SpacingMedium),
            verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            if (limitRub == null) {
                Text(stringResource(R.string.history_budget_no_limit))
            } else {
                val overLimit = totalSpentRub > limitRub
                val progress = if (limitRub > 0) {
                    (totalSpentRub.toFloat() / limitRub).coerceIn(0f, 1f)
                } else {
                    if (overLimit) 1f else 0f
                }
                val format = NumberFormat.getIntegerInstance()
                Text(
                    text = stringResource(
                        R.string.history_budget_spent,
                        format.format(totalSpentRub),
                        format.format(limitRub)
                    )
                )
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (overLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                if (overLimit) {
                    Text(
                        text = stringResource(R.string.history_budget_exceeded),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
