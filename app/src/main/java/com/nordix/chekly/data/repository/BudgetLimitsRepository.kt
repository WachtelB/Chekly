package com.nordix.chekly.data.repository

import com.nordix.chekly.data.model.budget.MonthlyBudgetLimits
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.SelectedPeriod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface BudgetLimitsRepository {
    val updates: Flow<Unit>
        get() = flowOf(Unit)

    suspend fun loadMonthlyLimits(
        monthIndex: Int,
        year: Int,
        simulateError: Boolean = false
    ): MonthlyBudgetLimits

    fun observeYearLimits(year: Int): Flow<List<MonthlyBudgetLimits>>

    suspend fun saveLimit(period: SelectedPeriod, category: ReceiptCategory, amountRub: Long?)
}
