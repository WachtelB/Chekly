package com.nordix.chekly.budget

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.R
import com.nordix.chekly.data.model.MONTHS_PER_YEAR
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.repository.BudgetLimitsRepository
import com.nordix.chekly.data.repository.PeriodRepository
import com.nordix.chekly.data.repository.ReceiptRepository
import com.nordix.chekly.data.repository.impl.observeRefreshedPeriods
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val KEY_RANGE = "budget_range"

@OptIn(ExperimentalCoroutinesApi::class)
internal class BudgetViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val receipts: ReceiptRepository,
    private val periods: PeriodRepository,
    private val budgetLimits: BudgetLimitsRepository,
    private val onTokenChanged: (String) -> Unit
) : ViewModel() {
    private val range = savedStateHandle.getStateFlow(KEY_RANGE, BudgetRange.MONTH)
    private val selectedWeek = MutableStateFlow<Pair<SelectedPeriod, Int>?>(null)
    private val reload = MutableStateFlow(0)
    private var appliedReload = 0
    private val editor = MutableStateFlow<BudgetLimitEditor?>(null)

    private val periodAndLimits = periods.selectedPeriod.flatMapLatest { period ->
        budgetLimits.observeYearLimits(period.year).map { limits -> period to limits }
    }
    private val yearly = range.map { it == BudgetRange.YEAR }.distinctUntilChanged()
    private val purchases = combine(periods.selectedPeriod, yearly, reload) {
        period, loadYear, request -> Triple(period, loadYear, request)
    }.flatMapLatest { (period, loadYear, request) ->
        val forceRefresh = appliedReload != request
        appliedReload = request
        val selectedPeriods = if (loadYear) {
            List(MONTHS_PER_YEAR) { month -> SelectedPeriod(month, period.year) }
        } else {
            listOf(period)
        }
        receipts.observeRefreshedPeriods(selectedPeriods, forceRefresh).map { loaded ->
            Purchases(period, loadYear, receipts = loaded)
        }.catch { failure ->
            if (failure !is IOException) throw failure
            val error = (failure as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable
            emit(Purchases(period, loadYear, error = error))
        }
    }

    private val overview = combine(periodAndLimits, purchases, range, selectedWeek) { (period, limits), result, selectedRange, week ->
        val weekIndex = week?.takeIf { it.first == period }?.second
        when {
            result.period != period || result.loadYear != (selectedRange == BudgetRange.YEAR) ->
                BudgetUiState(period = period, range = selectedRange, isLoading = true)
            result.receipts != null -> budgetOverview(period, selectedRange, result.receipts, limits, weekIndex)
            else -> BudgetUiState(period = period, range = selectedRange, isLoading = result.error == null, loadError = result.error)
        }
    }
    val uiState = combine(overview, editor) { budget, draft -> budget.copy(editor = draft) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5.seconds),
            BudgetUiState(period = periods.selectedPeriod.value, range = range.value, isLoading = true)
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
                if (draft.canSelectCategory && draft.period == uiState.value.period) {
                    draft.copy(
                        category = action.category,
                        amount = amountFor(action.category),
                        canRemove = action.category in uiState.value.limits.byCategory,
                        errorRes = null
                    )
                } else draft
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
            canRemove = selected in state.limits.byCategory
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
                budgetLimits.saveLimit(draft.period, draft.category, if (remove) null else amount)
                editor.value = null
            } catch (_: IOException) {
                editor.value = draft.copy(errorRes = R.string.budget_save_error)
            }
        }
    }
    private data class Purchases(
        val period: SelectedPeriod,
        val loadYear: Boolean,
        val receipts: List<Receipt>? = null,
        val error: ReceiptRequestError? = null
    )

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as CheklyApplication
                BudgetViewModel(
                    createSavedStateHandle(), application.receipts, application.periods,
                    application.budgetLimits, application::updateHistoryToken
                )
            }
        }
    }
}
