package com.nordix.chekly.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.text.ParsePosition
import java.text.SimpleDateFormat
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

internal suspend fun Receipt.matchesQuery(query: String): Boolean =
    query.isEmpty() || shopName.normalizeForSearch().contains(query) ||
        category.normalizeForSearch().contains(query) || shopAddress.normalizeForSearch().contains(query) ||
        items.any { item ->
            currentCoroutineContext().ensureActive()
            item.name.normalizeForSearch().contains(query)
        }

internal fun List<Receipt>.sortedForHistory(sortOrder: ReceiptSortOrder): List<Receipt> = when (sortOrder) {
    ReceiptSortOrder.BY_DATE_DESC -> {
        val dateFormat = SimpleDateFormat("d MMM yyyy, HH:mm", russianLocale)
        dateFormat.isLenient = false
        sortedByDescending { dateFormat.parse(it.dateText, ParsePosition(0))?.time ?: Long.MIN_VALUE }
    }
    ReceiptSortOrder.BY_AMOUNT_DESC -> sortedByDescending { it.amountRub }
    ReceiptSortOrder.BY_AMOUNT_ASC -> sortedBy { it.amountRub }
}
