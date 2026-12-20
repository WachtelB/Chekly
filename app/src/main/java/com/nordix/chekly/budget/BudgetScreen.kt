package com.nordix.chekly.budget

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nordix.chekly.R
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.history.list.components.ReceiptLoadErrorView
import com.nordix.chekly.main.MainAction
import com.nordix.chekly.main.components.TopHeaderBar
import com.nordix.chekly.main.components.allMonths
import com.nordix.chekly.main.states.LoadingStateView
import com.nordix.chekly.ui.theme.CheklyDimens

@Composable
internal fun BudgetScreenContainer(
    onBack: () -> Unit,
    onMainAction: (MainAction) -> Unit,
    viewModel: BudgetViewModel = viewModel(factory = BudgetViewModel.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(enabled = state.editor == null, onBack = onBack)

    Column(modifier = Modifier.fillMaxSize()) {
        TopHeaderBar(
            periodText = stringResource(
                R.string.period_month_year,
                allMonths[state.period.monthIndex],
                state.period.year
            ),
            onPrevClick = { onMainAction(MainAction.PrevMonthClick) },
            onNextClick = { onMainAction(MainAction.NextMonthClick) },
            onProfileClick = { onMainAction(MainAction.ProfileClick) },
            onPeriodClick = { onMainAction(MainAction.OpenMonthPicker) }
        )
        val error = state.loadError
        when {
            error != null -> {
                BudgetPeriodSelector(state, viewModel::onAction, Modifier.padding(CheklyDimens.ScreenPadding))
                ReceiptLoadErrorView(error, viewModel::retry, viewModel::updateToken, onBack)
            }
            state.isLoading -> {
                BudgetPeriodSelector(state, viewModel::onAction, Modifier.padding(CheklyDimens.ScreenPadding))
                LoadingStateView()
            }
            else -> BudgetScreen(state, viewModel::onAction)
        }
    }
    state.editor?.let { BudgetLimitDialog(it, viewModel::onAction) }
}

@Composable
private fun BudgetScreen(
    state: BudgetUiState,
    onAction: (BudgetAction) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(CheklyDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingMedium)
    ) {
        item { BudgetPeriodSelector(state, onAction) }
        item { BudgetSummaryCard(state.totalSpentRub, state.limits) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingMedium)
            ) {
                Text(
                    text = stringResource(R.string.budget_category_limits),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                if (state.range == BudgetRange.MONTH) {
                    Button(onClick = { onAction(BudgetAction.AddLimit) }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text(stringResource(R.string.budget_add_limit))
                    }
                }
            }
        }
        if (state.limits.byCategory.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.budget_no_limits),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        val categories = ReceiptCategory.entries.filter {
            it == ReceiptCategory.OTHER || it in state.limits.byCategory || it in state.spentByCategory
        }
        items(categories, key = { it.name }) { category ->
            CategoryBudgetRow(
                category = category,
                spent = state.spentByCategory[category] ?: 0L,
                limit = state.limits.byCategory[category],
                onEdit = if (state.range == BudgetRange.MONTH) {
                    { onAction(BudgetAction.EditLimit(category)) }
                } else null
            )
        }
    }
}

@Composable
private fun BudgetPeriodSelector(
    state: BudgetUiState,
    onAction: (BudgetAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.fillMaxWidth()) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            BudgetRange.entries.forEachIndexed { index, range ->
                SegmentedButton(
                    shape = SegmentedButtonDefaults.itemShape(index, BudgetRange.entries.size),
                    onClick = { onAction(BudgetAction.SelectRange(range)) },
                    selected = state.range == range,
                    icon = {},
                    label = { Text(stringResource(range.nameRes)) }
                )
            }
        }

        state.week?.let { week ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    enabled = state.weekIndex > 0,
                    onClick = { onAction(BudgetAction.SelectWeek(state.weekIndex - 1)) }
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.budget_previous_week))
                }
                Text(stringResource(R.string.budget_week_label, week.first, week.last))
                IconButton(
                    enabled = state.weekIndex + 1 < state.weekCount,
                    onClick = { onAction(BudgetAction.SelectWeek(state.weekIndex + 1)) }
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.budget_next_week))
                }
            }
        }
    }
}
