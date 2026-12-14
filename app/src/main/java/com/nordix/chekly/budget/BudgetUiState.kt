package com.nordix.chekly.budget

import com.nordix.chekly.data.model.budget.MonthlyBudgetLimits
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.receiptDateFormat
import java.text.ParsePosition
import java.util.Calendar

internal data class BudgetUiState(
    val period: SelectedPeriod = SelectedPeriod(),
    val range: BudgetRange = BudgetRange.MONTH,
    val week: IntRange? = null,
    val weekIndex: Int = 0,
    val weekCount: Int = 0,
    val totalSpentRub: Long = 0L,
    val spentByCategory: Map<ReceiptCategory, Long> = emptyMap(),
    val limits: MonthlyBudgetLimits = MonthlyBudgetLimits(0L, emptyMap()),
    val editor: BudgetLimitEditor? = null,
    val isLoading: Boolean = false,
    val loadError: ReceiptRequestError? = null
)

internal fun budgetOverview(
    period: SelectedPeriod,
    range: BudgetRange,
    receipts: List<Receipt>,
    yearLimits: List<MonthlyBudgetLimits>,
    selectedWeek: Int?
): BudgetUiState {
    val monthLimits = yearLimits[period.monthIndex]
    val yearReceipts = receipts.filter { it.year == period.year }
    val monthReceipts = yearReceipts.filter { it.monthIndex == period.monthIndex }
    return when (range) {
        BudgetRange.MONTH -> summarizeBudget(period, range, monthReceipts, monthLimits)
        BudgetRange.YEAR -> {
            val categories = ReceiptCategory.entries.associateWith { category ->
                yearLimits.sumOf { it.byCategory[category] ?: 0L }
            }.filterValues { it > 0L }
            val limits = MonthlyBudgetLimits(categories.values.sum(), categories)
            summarizeBudget(period, range, yearReceipts, limits)
        }
        BudgetRange.WEEK -> weeklyBudget(period, monthReceipts, monthLimits, selectedWeek)
    }
}

private fun weeklyBudget(
    period: SelectedPeriod,
    receipts: List<Receipt>,
    monthLimits: MonthlyBudgetLimits,
    selectedWeek: Int?
): BudgetUiState {
    val dateFormat = receiptDateFormat()
    val calendar = Calendar.getInstance()
    val receiptsWithDays = receipts.mapNotNull { receipt ->
        dateFormat.parse(receipt.dateText, ParsePosition(0))?.let { date ->
            calendar.time = date
            calendar.get(Calendar.DAY_OF_MONTH) to receipt
        }
    }
    val weeks = period.weeksInMonth()
    val latestDay = receiptsWithDays.maxOfOrNull { it.first } ?: weeks.first().first
    val weekIndex = selectedWeek?.coerceIn(weeks.indices)
        ?: weeks.indexOfFirst { latestDay in it }.coerceAtLeast(0)
    val week = weeks[weekIndex]
    val daysInMonth = weeks.last().last
    val categories = monthLimits.byCategory.mapValues { (_, monthlyLimit) ->
        monthlyLimit * week.last / daysInMonth - monthlyLimit * (week.first - 1) / daysInMonth
    }
    val limits = MonthlyBudgetLimits(categories.values.sum(), categories)
    val weekReceipts = receiptsWithDays.filter { (day, _) -> day in week }.map { it.second }
    return summarizeBudget(period, BudgetRange.WEEK, weekReceipts, limits).copy(
        week = week,
        weekIndex = weekIndex,
        weekCount = weeks.size
    )
}

private fun summarizeBudget(
    period: SelectedPeriod,
    range: BudgetRange,
    receipts: List<Receipt>,
    limits: MonthlyBudgetLimits
): BudgetUiState = BudgetUiState(
    period = period,
    range = range,
    totalSpentRub = receipts.sumOf { it.amountRub },
    spentByCategory = receipts.groupBy { ReceiptCategory.forReceipt(it.category) }.mapValues { (_, categoryReceipts) ->
        categoryReceipts.sumOf { it.amountRub }
    },
    limits = limits
)
