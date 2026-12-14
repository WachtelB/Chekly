package com.nordix.chekly

import com.nordix.chekly.data.model.budget.MonthlyBudgetLimits
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.repository.BudgetLimitsRepository
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf

internal class FakeBudgetLimitsRepository(
    private val totalRub: Long = 27_000,
    private val delayMillis: Long = 0L
) : BudgetLimitsRepository {
    override suspend fun loadMonthlyLimits(monthIndex: Int, year: Int, simulateError: Boolean): MonthlyBudgetLimits {
        delay(delayMillis)
        if (simulateError) throw IOException()
        return MonthlyBudgetLimits(totalRub, emptyMap())
    }

    override fun observeYearLimits(year: Int) = flowOf(emptyList<MonthlyBudgetLimits>())

    override suspend fun saveLimit(period: SelectedPeriod, category: ReceiptCategory, amountRub: Long?) {
        error("Saving budget limits is outside these tests")
    }
}
