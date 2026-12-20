package com.nordix.chekly.budget

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.R
import com.nordix.chekly.data.BudgetLimitsRepository
import com.nordix.chekly.data.ReceiptCategory
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.data.SelectedPeriod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

private const val KEY_RANGE = "budget_range"

@OptIn(ExperimentalCoroutinesApi::class)
internal class BudgetViewModel(private val savedStateHandle: SavedStateHandle) : ViewModel() {
    private val range = savedStateHandle.getStateFlow(KEY_RANGE, BudgetRange.MONTH)
    private val selectedWeek = MutableStateFlow<Pair<SelectedPeriod, Int>?>(null)
    private val editor = MutableStateFlow<BudgetLimitEditor?>(null)

    private val periodAndLimits = ReceiptRepository.selectedPeriod.flatMapLatest { period ->
        BudgetLimitsRepository.observeYearLimits(period.year).map { limits -> period to limits }
    }
    private val overview = combine(periodAndLimits, ReceiptRepository.receipts, range, selectedWeek) {
        (period, limits), receipts, selectedRange, week ->
        val weekIndex = week?.takeIf { it.first == period }?.second
        budgetOverview(period, selectedRange, receipts, limits, weekIndex)
    }
    val uiState = combine(overview, editor) { budget, draft -> budget.copy(editor = draft) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BudgetUiState(range = range.value))

    fun onAction(action: BudgetAction) {
        when (action) {
            is BudgetAction.SelectRange -> savedStateHandle[KEY_RANGE] = action.range
            is BudgetAction.SelectWeek -> selectedWeek.value = uiState.value.period to action.index
            BudgetAction.AddLimit -> openEditor()
            is BudgetAction.EditLimit -> openEditor(action.category)
            is BudgetAction.SelectCategory -> edit { draft ->
                draft.copy(category = action.category, amount = amountFor(action.category), errorRes = null)
            }
            is BudgetAction.ChangeAmount -> edit { it.copy(amount = action.amount, errorRes = null) }
            BudgetAction.SaveLimit -> saveLimit()
            BudgetAction.RemoveLimit -> saveLimit(remove = true)
            BudgetAction.CloseEditor -> if (editor.value?.isSaving != true) editor.value = null
        }
    }

    private fun openEditor(category: ReceiptCategory? = null) {
        val state = uiState.value
        if (state.range != BudgetRange.MONTH || editor.value != null) return
        val selected = category ?: ReceiptCategory.entries.firstOrNull { it !in state.limits.byCategory }
            ?: ReceiptCategory.entries.first()
        editor.value = BudgetLimitEditor(
            period = state.period,
            category = selected,
            amount = amountFor(selected),
            canSelectCategory = category == null
        )
    }

    private fun amountFor(category: ReceiptCategory): String =
        uiState.value.limits.byCategory[category]?.toString().orEmpty()

    private fun edit(update: (BudgetLimitEditor) -> BudgetLimitEditor) {
        val draft = editor.value ?: return
        if (!draft.isSaving) editor.value = update(draft)
    }

    private fun saveLimit(remove: Boolean = false) {
        val draft = editor.value ?: return
        if (draft.isSaving) return
        val amount = draft.amount.trim().toLongOrNull()
        if (!remove && (amount == null || amount !in 1..MAX_MONTHLY_LIMIT_RUB)) {
            editor.value = draft.copy(errorRes = R.string.budget_invalid_amount)
            return
        }
        editor.value = draft.copy(isSaving = true, errorRes = null)
        viewModelScope.launch {
            try {
                BudgetLimitsRepository.saveLimit(draft.period, draft.category, if (remove) null else amount)
                editor.value = null
            } catch (_: IOException) {
                editor.value = draft.copy(errorRes = R.string.budget_save_error)
            }
        }
    }
}
