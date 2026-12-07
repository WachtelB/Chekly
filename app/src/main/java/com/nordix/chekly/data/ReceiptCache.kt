package com.nordix.chekly.data

import kotlinx.coroutines.flow.Flow

interface ReceiptCache {
    fun observeForPeriod(period: SelectedPeriod): Flow<List<Receipt>>
    fun observeReceipt(id: String): Flow<Receipt?>
}
