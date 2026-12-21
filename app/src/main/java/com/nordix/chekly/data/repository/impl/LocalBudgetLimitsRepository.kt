package com.nordix.chekly.data.repository.impl

import android.content.Context
import androidx.datastore.migrations.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nordix.chekly.data.model.MONTHS_PER_YEAR
import com.nordix.chekly.data.model.budget.MonthlyBudgetLimits
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.repository.BudgetLimitsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val PREFERENCES_NAME = "budget_limits"
private const val KEY_LIMITS = "monthly_limits"
private val demoBudgetLoadDelay = 550.milliseconds

private val Context.budgetLimitsStore by preferencesDataStore(
    name = PREFERENCES_NAME,
    produceMigrations = { context ->
        listOf(SharedPreferencesMigration(context, PREFERENCES_NAME, setOf(KEY_LIMITS)) { old, current ->
            val saved = old.getString(KEY_LIMITS, null)
            val limits = try {
                saved?.let { Json.decodeFromString<Map<String, Long>>(it) }.orEmpty()
            } catch (_: SerializationException) {
                emptyMap()
            }
            current.toMutablePreferences().apply {
                for ((name, amount) in limits) {
                    val key = longPreferencesKey(name)
                    if (this[key] == null) this[key] = amount
                }
            }
        })
    }
)

internal class LocalBudgetLimitsRepository @Inject constructor(
    @ApplicationContext context: Context
) : BudgetLimitsRepository {
    private val dataStore = context.applicationContext.budgetLimitsStore
    private val defaultLimits = mapOf(
        ReceiptCategory.GROCERIES to 15_000L,
        ReceiptCategory.TRANSPORT to 5_000L,
        ReceiptCategory.CAFES to 3_000L,
        ReceiptCategory.ENTERTAINMENT to 4_000L
    )

    override val updates: Flow<Unit> = dataStore.data.map { }.catch { failure ->
        if (failure !is IOException) throw failure
    }

    override fun observeYearLimits(year: Int): Flow<List<MonthlyBudgetLimits>> = dataStore.data.map { amounts ->
        List(MONTHS_PER_YEAR) { monthIndex -> monthlyLimits(SelectedPeriod(monthIndex, year), amounts) }
    }

    override suspend fun saveLimit(period: SelectedPeriod, category: ReceiptCategory, amountRub: Long?) {
        dataStore.edit { it[limitKey(period, category)] = amountRub ?: 0L }
    }

    override suspend fun loadMonthlyLimits(
        monthIndex: Int,
        year: Int,
        simulateError: Boolean
    ): MonthlyBudgetLimits {
        delay(demoBudgetLoadDelay)
        if (simulateError) throw IOException()
        return monthlyLimits(SelectedPeriod(monthIndex, year), dataStore.data.first())
    }

    private fun monthlyLimits(
        period: SelectedPeriod,
        amounts: Preferences
    ): MonthlyBudgetLimits {
        val byCategory = ReceiptCategory.entries.mapNotNull { category ->
            val limit = amounts[limitKey(period, category)] ?: defaultLimits[category]
            limit?.takeIf { it > 0L }?.let { category to it }
        }.toMap()
        return MonthlyBudgetLimits(totalLimitRub = byCategory.values.sum(), byCategory = byCategory)
    }

    private fun limitKey(period: SelectedPeriod, category: ReceiptCategory) =
        longPreferencesKey("${period.year}_${period.monthIndex}_${category.name}")
}
