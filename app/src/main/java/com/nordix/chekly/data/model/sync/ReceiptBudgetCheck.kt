package com.nordix.chekly.data.model.sync

import com.nordix.chekly.data.model.budget.MonthlyBudgetLimits
import com.nordix.chekly.data.model.Receipt

internal data class ReceiptBudgetCheck(val spentRub: Long, val limitRub: Long?) {
    val excessRub: Long
        get() = limitRub?.let { (spentRub - it).coerceAtLeast(0L) } ?: 0L

    companion object {
        fun calculate(receipts: List<Receipt>, limits: MonthlyBudgetLimits): ReceiptBudgetCheck =
            ReceiptBudgetCheck(receipts.sumOf { it.amountRub }, limits.totalLimitRub.takeIf { it > 0 })
    }
}
