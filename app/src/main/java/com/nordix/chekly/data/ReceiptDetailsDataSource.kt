package com.nordix.chekly.data

interface ReceiptDetailsDataSource {
    suspend fun loadReceipt(id: String): Receipt
    suspend fun saveReceipt(receipt: Receipt): Receipt
}
