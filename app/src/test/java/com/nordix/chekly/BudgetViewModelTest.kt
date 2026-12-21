package com.nordix.chekly

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.budget.BudgetAction
import com.nordix.chekly.budget.BudgetRange
import com.nordix.chekly.budget.BudgetViewModel
import com.nordix.chekly.data.model.MONTHS_PER_YEAR
import com.nordix.chekly.data.model.budget.MonthlyBudgetLimits
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.repository.BudgetLimitsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetViewModelTest {
    @Test
    fun switchingBetweenMonthAndWeekKeepsTheSameReceiptsLoad() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val requests = mutableListOf<SelectedPeriod>()
        val receipts = object : FakeReceiptRepository() {
            override suspend fun refreshPeriod(period: SelectedPeriod) {
                requests += period
            }
        }
        val limits = object : BudgetLimitsRepository by FakeBudgetLimitsRepository() {
            override fun observeYearLimits(year: Int) = flowOf(List(MONTHS_PER_YEAR) {
                MonthlyBudgetLimits(500L, mapOf(ReceiptCategory.GROCERIES to 500L))
            })
        }
        val budget = BudgetViewModel(SavedStateHandle(), receipts, FakePeriodRepository(), limits, FakeHistoryConnection)
        val subscription = backgroundScope.launch { budget.uiState.collect {} }
        try {
            runCurrent()
            assertEquals(listOf(SelectedPeriod()), requests)

            budget.onAction(BudgetAction.SelectRange(BudgetRange.WEEK))
            runCurrent()
            assertEquals(BudgetRange.WEEK, budget.uiState.value.range)
            assertFalse(budget.uiState.value.isLoading)
            budget.onAction(BudgetAction.SelectRange(BudgetRange.MONTH))
            runCurrent()
            assertEquals(listOf(SelectedPeriod()), requests)
            assertEquals(BudgetRange.MONTH, budget.uiState.value.range)

            budget.onAction(BudgetAction.AddLimit)
            budget.onAction(BudgetAction.SelectCategory(ReceiptCategory.GROCERIES))
            runCurrent()
            val editor = checkNotNull(budget.uiState.value.editor)
            assertEquals("500", editor.amount)
            assertTrue(editor.canRemove)
        } finally {
            subscription.cancel()
            budget.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
