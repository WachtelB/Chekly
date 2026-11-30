package com.nordix.chekly.data

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

@Immutable
data class MonthlyBudgetLimits(
    val totalLimitRub: Long,
    val byCategory: Map<String, Long>
)

interface BudgetLimitsDataSource {
    suspend fun loadMonthlyLimits(
        monthIndex: Int,
        year: Int,
        simulateError: Boolean = false,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ): MonthlyBudgetLimits
}

object BudgetLimitsRepository : BudgetLimitsDataSource {
    private val limitsByCategory = mapOf(
        "Продукты" to 15_000L,
        "Транспорт" to 5_000L,
        "Кафе" to 3_000L,
        "Развлечения" to 4_000L
    )
    private val limits = MonthlyBudgetLimits(
        totalLimitRub = limitsByCategory.values.sum(),
        byCategory = limitsByCategory
    )

    override suspend fun loadMonthlyLimits(
        monthIndex: Int,
        year: Int,
        simulateError: Boolean,
        ioDispatcher: CoroutineDispatcher
    ): MonthlyBudgetLimits = withContext(ioDispatcher) {
        delay(550.milliseconds)
        if (simulateError) {
            throw IOException("Лимиты бюджета временно недоступны")
        }
        limits
    }
}
