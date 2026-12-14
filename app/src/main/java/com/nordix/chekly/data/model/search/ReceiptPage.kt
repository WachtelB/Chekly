package com.nordix.chekly.data.model.search

data class ReceiptPage(
    val hasAnyInPeriod: Boolean,
    val totalSpentRub: Long,
    val nextCursor: String?
)

internal fun ReceiptSearchResponse.toReceiptPage() = ReceiptPage(hasAnyInPeriod, totalSpentRub, nextCursor)
