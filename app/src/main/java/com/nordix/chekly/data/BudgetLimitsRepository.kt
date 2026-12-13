package com.nordix.chekly.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

private val demoBudgetLoadDelay = 550.milliseconds

object BudgetLimitsRepository : BudgetLimitsDataSource {
    private val demoLimitsByCategory = mapOf(
        ReceiptCategory.GROCERIES to 15_000L,
        ReceiptCategory.TRANSPORT to 5_000L,
        ReceiptCategory.CAFES to 3_000L,
        ReceiptCategory.ENTERTAINMENT to 4_000L
    )
    private val limits = MonthlyBudgetLimits(
        totalLimitRub = demoLimitsByCategory.values.sum(),
        byCategory = demoLimitsByCategory
    )

    override suspend fun loadMonthlyLimits(
        monthIndex: Int,
        year: Int,
        simulateError: Boolean,
        ioDispatcher: CoroutineDispatcher
    ): MonthlyBudgetLimits = withContext(ioDispatcher) {
        delay(demoBudgetLoadDelay)
        if (simulateError) {
            throw IOException()
        }
        limits
    }
}
