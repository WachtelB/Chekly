package com.nordix.chekly.history.domain

import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.budget.MonthlyBudgetLimits
import com.nordix.chekly.data.model.search.HistorySync
import com.nordix.chekly.data.model.search.ReceiptPage
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.repository.BudgetLimitsRepository
import com.nordix.chekly.data.repository.ReceiptRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope

internal class LoadHistoryPage(
    private val receipts: ReceiptRepository,
    private val budgetLimits: BudgetLimitsRepository,
    private val now: () -> Long = System::currentTimeMillis
) {
    @Inject
    constructor(receipts: ReceiptRepository, budgetLimits: BudgetLimitsRepository) :
        this(receipts, budgetLimits, System::currentTimeMillis)

    suspend operator fun invoke(
        period: SelectedPeriod,
        normalizedQuery: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        simulateLimitsError: Boolean,
        cached: HistorySync?
    ): Result = supervisorScope {
        val query = if (simulateLimitsError) "" else normalizedQuery
        val canUseCachedPage = normalizedQuery.isEmpty()
        val receiptsDeferred = async {
            cached?.page ?: receipts.refreshPage(period, query, category, sortOrder)
        }
        val limitsDeferred = async {
            budgetLimits.loadMonthlyLimits(
                monthIndex = period.monthIndex,
                year = period.year,
                simulateError = simulateLimitsError
            )
        }

        val search = try {
            receiptsDeferred.await()
        } catch (error: IOException) {
            limitsDeferred.cancel()
            throw error
        }
        val limits = try {
            limitsDeferred.await()
        } catch (_: IOException) {
            null
        }

        val syncedAt = cached?.syncedAtMillis ?: if (canUseCachedPage) {
            receipts.readSync(period, category, sortOrder)?.syncedAtMillis
        } else {
            now()
        }
        Result(search, limits, syncedAt)
    }

    data class Result(
        val page: ReceiptPage,
        val limits: MonthlyBudgetLimits?,
        val syncedAtMillis: Long?
    )
}
