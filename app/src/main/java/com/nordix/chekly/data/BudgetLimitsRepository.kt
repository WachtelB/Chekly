package com.nordix.chekly.data

import android.content.Context
import android.content.SharedPreferences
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
import kotlinx.serialization.json.Json
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

private const val PREFERENCES_NAME = "budget_limits"
private const val KEY_LIMITS = "monthly_limits"
private val demoBudgetLoadDelay = 550.milliseconds

object BudgetLimitsRepository : BudgetLimitsDataSource {
    private val demoLimitsByCategory = mapOf(
        ReceiptCategory.GROCERIES to 15_000L,
        ReceiptCategory.TRANSPORT to 5_000L,
        ReceiptCategory.CAFES to 3_000L,
        ReceiptCategory.ENTERTAINMENT to 4_000L
    )
    private var context: Context? = null
    private var preferences: SharedPreferences? = null
    private val savedLimits = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val saveLock = Mutex()

    override val updates: Flow<Unit> = flow {
        loadSavedLimits()
        emitAll(savedLimits.map { })
    }

    internal fun initialize(context: Context) {
        this.context = context.applicationContext
    }

    private suspend fun loadSavedLimits() {
        if (context == null) return
        withContext(Dispatchers.IO) {
            saveLock.withLock {
                if (preferences != null) return@withLock
                val store = context?.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE) ?: return@withLock
                val saved = store.getString(KEY_LIMITS, null)
                if (saved != null) {
                    savedLimits.value = runCatching { Json.decodeFromString<Map<String, Long>>(saved) }
                        .getOrDefault(emptyMap())
                }
                preferences = store
            }
        }
    }

    internal fun observeYearLimits(year: Int): Flow<List<MonthlyBudgetLimits>> = flow {
        loadSavedLimits()
        emitAll(savedLimits.map { amounts ->
            List(MONTHS_PER_YEAR) { monthIndex -> monthlyLimits(SelectedPeriod(monthIndex, year), amounts) }
        })
    }

    internal suspend fun saveLimit(period: SelectedPeriod, category: ReceiptCategory, amountRub: Long?) {
        loadSavedLimits()
        withContext(Dispatchers.IO) {
            saveLock.withLock {
                val store = preferences ?: throw IOException()
                val updated = savedLimits.value + (limitKey(period, category) to (amountRub ?: 0L))
                if (!store.edit().putString(KEY_LIMITS, Json.encodeToString(updated)).commit()) {
                    throw IOException()
                }
                savedLimits.value = updated
            }
        }
    }

    override suspend fun loadMonthlyLimits(
        monthIndex: Int,
        year: Int,
        simulateError: Boolean,
        ioDispatcher: CoroutineDispatcher
    ): MonthlyBudgetLimits = withContext(ioDispatcher) {
        loadSavedLimits()
        delay(demoBudgetLoadDelay)
        if (simulateError) {
            throw IOException()
        }
        monthlyLimits(SelectedPeriod(monthIndex, year), savedLimits.value)
    }

    private fun monthlyLimits(period: SelectedPeriod, amounts: Map<String, Long>): MonthlyBudgetLimits {
        val byCategory = ReceiptCategory.entries.mapNotNull { category ->
            val limit = amounts[limitKey(period, category)] ?: demoLimitsByCategory[category]
            limit?.takeIf { it > 0L }?.let { category to it }
        }.toMap()
        return MonthlyBudgetLimits(totalLimitRub = byCategory.values.sum(), byCategory = byCategory)
    }

    private fun limitKey(period: SelectedPeriod, category: ReceiptCategory): String =
        "${period.year}_${period.monthIndex}_${category.name}"
}
