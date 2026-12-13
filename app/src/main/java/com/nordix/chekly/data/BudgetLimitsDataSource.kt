package com.nordix.chekly.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface BudgetLimitsDataSource {
    val updates: Flow<Unit>
        get() = flowOf(Unit)

    suspend fun loadMonthlyLimits(
        monthIndex: Int,
        year: Int,
        simulateError: Boolean = false,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ): MonthlyBudgetLimits
}
