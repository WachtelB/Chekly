package com.nordix.chekly.data

import java.util.Locale

enum class ReceiptSortOrder {
    BY_DATE_DESC,
    BY_AMOUNT_DESC,
    BY_AMOUNT_ASC
}

data class ReceiptSearchResponse(
    val receipts: List<Receipt>,
    val hasAnyInPeriod: Boolean,
    val totalSpentRub: Long,
    val nextCursor: String? = null
)

interface ReceiptsDataSource {
    suspend fun searchReceipts(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String? = null
    ): ReceiptSearchResponse
}

interface ReceiptDetailsDataSource {
    suspend fun loadReceipt(id: String): Receipt
    suspend fun saveReceipt(receipt: Receipt): Receipt
}

interface ReceiptDataSource : ReceiptsDataSource, ReceiptDetailsDataSource

internal val russianLocale: Locale = Locale.forLanguageTag("ru-RU")

internal fun String.normalizeForSearch(): String =
    trim().lowercase(russianLocale).replace('ё', 'е')
