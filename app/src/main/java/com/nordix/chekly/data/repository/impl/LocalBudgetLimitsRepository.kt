package com.nordix.chekly.data.repository.impl

import android.content.Context
import com.nordix.chekly.data.model.MONTHS_PER_YEAR
import com.nordix.chekly.data.model.budget.MonthlyBudgetLimits
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.repository.BudgetLimitsRepository
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val PREFERENCES_NAME = "budget_limits"
private const val KEY_LIMITS = "monthly_limits"
private val demoBudgetLoadDelay = 550.milliseconds

internal class LocalBudgetLimitsRepository(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : BudgetLimitsRepository {
    private val appContext = context.applicationContext
    private val preferences by lazy { appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE) }
    private val savedLimits by lazy { MutableStateFlow(readLimits()) }
    private val saveLock = Mutex()
    private val defaultLimits = mapOf(
        ReceiptCategory.GROCERIES to 15_000L,
        ReceiptCategory.TRANSPORT to 5_000L,
        ReceiptCategory.CAFES to 3_000L,
        ReceiptCategory.ENTERTAINMENT to 4_000L
    )

    override val updates: Flow<Unit> = flow {
        emitAll(limitState().map { })
    }

    override fun observeYearLimits(year: Int): Flow<List<MonthlyBudgetLimits>> = flow {
        emitAll(limitState().map { amounts ->
            List(MONTHS_PER_YEAR) { monthIndex -> monthlyLimits(SelectedPeriod(monthIndex, year), amounts) }
        })
    }

    override suspend fun saveLimit(period: SelectedPeriod, category: ReceiptCategory, amountRub: Long?) {
        withContext(ioDispatcher) {
            saveLock.withLock {
                val updated = savedLimits.value + (limitKey(period, category) to (amountRub ?: 0L))
                if (!preferences.edit().putString(KEY_LIMITS, Json.encodeToString(updated)).commit()) {
                    throw IOException()
                }
                savedLimits.value = updated
            }
        }
    }

    override suspend fun loadMonthlyLimits(
        monthIndex: Int,
        year: Int,
        simulateError: Boolean
    ): MonthlyBudgetLimits {
        delay(demoBudgetLoadDelay)
        if (simulateError) throw IOException()
        return monthlyLimits(SelectedPeriod(monthIndex, year), limitState().value)
    }

    private suspend fun limitState() = withContext(ioDispatcher) { savedLimits }

    private fun readLimits(): Map<String, Long> {
        val value = preferences.getString(KEY_LIMITS, null) ?: return emptyMap()
        return try {
            Json.decodeFromString(value)
        } catch (_: SerializationException) {
            emptyMap()
        }
    }

    private fun monthlyLimits(period: SelectedPeriod, amounts: Map<String, Long>): MonthlyBudgetLimits {
        val byCategory = ReceiptCategory.entries.mapNotNull { category ->
            val limit = amounts[limitKey(period, category)] ?: defaultLimits[category]
            limit?.takeIf { it > 0L }?.let { category to it }
        }.toMap()
        return MonthlyBudgetLimits(totalLimitRub = byCategory.values.sum(), byCategory = byCategory)
    }

    private fun limitKey(period: SelectedPeriod, category: ReceiptCategory): String =
        "${period.year}_${period.monthIndex}_${category.name}"
}
