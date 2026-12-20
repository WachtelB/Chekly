package com.nordix.chekly.data

internal suspend fun ReceiptsDataSource.loadMonthReceipts(period: SelectedPeriod): List<Receipt> {
    val receipts = linkedMapOf<String, Receipt>()
    val seenCursors = mutableSetOf<String>()
    var cursor: String? = null
    do {
        val page = searchReceipts(period, "", null, ReceiptSortOrder.BY_DATE_DESC, cursor)
        page.receipts.forEach { receipt -> receipts.putIfAbsent(receipt.id, receipt) }
        cursor = page.nextCursor
        if (cursor != null && !seenCursors.add(cursor)) {
            throw ReceiptRequestException(ReceiptRequestError.InvalidData)
        }
    } while (cursor != null)

    return receipts.values.toList()
}
