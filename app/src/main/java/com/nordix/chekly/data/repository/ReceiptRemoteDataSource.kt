package com.nordix.chekly.data.repository

import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptSearchResponse
import com.nordix.chekly.data.model.ReceiptSortOrder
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
