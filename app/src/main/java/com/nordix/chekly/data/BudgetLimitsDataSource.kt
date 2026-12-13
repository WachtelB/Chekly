package com.nordix.chekly.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

interface BudgetLimitsDataSource {
    suspend fun loadMonthlyLimits(
        monthIndex: Int,
        year: Int,
        simulateError: Boolean = false,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ): MonthlyBudgetLimits
}
