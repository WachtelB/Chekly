package com.nordix.chekly.data

interface ReceiptDataSource : ReceiptsDataSource, ReceiptDetailsDataSource {
    suspend fun createReceipt(receipt: Receipt): Receipt
}
