package com.nordix.chekly.data

data class ReceiptSearchResponse(
    val receipts: List<Receipt>,
    val hasAnyInPeriod: Boolean,
    val totalSpentRub: Long
)
