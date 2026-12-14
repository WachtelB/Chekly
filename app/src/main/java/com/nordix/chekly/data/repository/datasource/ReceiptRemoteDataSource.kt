package com.nordix.chekly.data.repository.datasource

import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.search.ReceiptSearchResponse
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
internal interface ReceiptRemoteDataSource {
    suspend fun searchReceipts(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String? = null
    ): ReceiptSearchResponse

    suspend fun loadReceipt(id: String): Receipt

    suspend fun saveReceipt(receipt: Receipt): Receipt

    suspend fun createReceipt(receipt: Receipt): Receipt

    suspend fun deleteReceipt(id: String)
}
