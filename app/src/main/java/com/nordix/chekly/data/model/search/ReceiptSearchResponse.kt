package com.nordix.chekly.data.model.search

import com.nordix.chekly.data.model.Receipt

data class ReceiptSearchResponse(
    val receipts: List<Receipt>,
    val hasAnyInPeriod: Boolean,
    val totalSpentRub: Long,
    val nextCursor: String? = null
)
