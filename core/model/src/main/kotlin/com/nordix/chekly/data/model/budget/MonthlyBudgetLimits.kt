package com.nordix.chekly.data.model.budget

import com.nordix.chekly.data.model.ReceiptCategory

data class MonthlyBudgetLimits(
    val totalLimitRub: Long,
    val byCategory: Map<ReceiptCategory, Long>
)
