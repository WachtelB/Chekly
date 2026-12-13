package com.nordix.chekly.budget

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.R
import com.nordix.chekly.data.BudgetLimitsRepository
import com.nordix.chekly.data.MONTHS_PER_YEAR
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptRequestError
import com.nordix.chekly.data.ReceiptRequestException
import com.nordix.chekly.data.ReceiptsDataSource
import com.nordix.chekly.data.loadMonthReceipts
import com.nordix.chekly.data.ReceiptCategory
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.data.SelectedPeriod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

private const val KEY_RANGE = "budget_range"

@OptIn(ExperimentalCoroutinesApi::class)
internal class BudgetViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val receipts: ReceiptsDataSource,
    private val onTokenChanged: (String) -> Unit
) : ViewModel() {
    private val range = savedStateHandle.getStateFlow(KEY_RANGE, BudgetRange.MONTH)
    private val selectedWeek = MutableStateFlow<Pair<SelectedPeriod, Int>?>(null)
    private val reload = MutableStateFlow(0)
    private val editor = MutableStateFlow<BudgetLimitEditor?>(null)

    private val periodAndLimits = ReceiptRepository.selectedPeriod.flatMapLatest { period ->
        BudgetLimitsRepository.observeYearLimits(period.year).map { limits -> period to limits }
    }
    private val purchases = combine(ReceiptRepository.selectedPeriod, range, ReceiptRepository.receipts, reload) {
        period, selectedRange, _, _ -> period to selectedRange
    }.flatMapLatest { (period, selectedRange) ->
        flow {
            emit(Purchases(period, selectedRange))
            val loaded = if (selectedRange == BudgetRange.YEAR) {
                (0 until MONTHS_PER_YEAR).flatMap { month -> receipts.loadMonthReceipts(SelectedPeriod(month, period.year)) }
            } else {
                receipts.loadMonthReceipts(period)
            }
            emit(Purchases(period, selectedRange, receipts = loaded))
        }.catch { failure ->
            if (failure !is IOException) throw failure
            val error = (failure as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable
            emit(Purchases(period, selectedRange, error = error))
        }
    }

    private val overview = combine(periodAndLimits, purchases, selectedWeek) { (period, limits), result, week ->
        val weekIndex = week?.takeIf { it.first == period }?.second
        when {
            result.period != period -> BudgetUiState(period = period, range = result.range, isLoading = true)
            result.receipts != null -> budgetOverview(period, result.range, result.receipts, limits, weekIndex)
            else -> BudgetUiState(period = period, range = result.range, isLoading = result.error == null, loadError = result.error)
        }
    }
    val uiState = combine(overview, editor) { budget, draft -> budget.copy(editor = draft) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(),
            BudgetUiState(period = ReceiptRepository.selectedPeriod.value, range = range.value, isLoading = true)
        )

    fun retry() {
        reload.update { it + 1 }
    }

    fun updateToken(token: String) {
        onTokenChanged(token)
    }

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
        if (state.range != BudgetRange.MONTH || state.isLoading || state.loadError != null || editor.value != null) return
        val selected = category ?: ReceiptCategory.entries.firstOrNull { it !in state.limits.byCategory }
            ?: ReceiptCategory.entries.first()
        editor.value = BudgetLimitEditor(
            period = state.period,
            category = selected,
            amount = amountFor(selected),
            canSelectCategory = category == null,
            canRemove = category != null && category in state.limits.byCategory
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
        if (draft.isSaving || (remove && !draft.canRemove)) return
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
    private data class Purchases(
        val period: SelectedPeriod,
        val range: BudgetRange,
        val receipts: List<Receipt>? = null,
        val error: ReceiptRequestError? = null
    )

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as CheklyApplication
                BudgetViewModel(createSavedStateHandle(), application.receipts, application::updateHistoryToken)
            }
        }
    }
}
