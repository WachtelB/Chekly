package com.nordix.chekly

import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.search.ReceiptPage
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.repository.ReceiptRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

internal abstract class FakeReceiptRepository : ReceiptRepository {
    override fun observeForPeriod(period: SelectedPeriod): Flow<List<Receipt>> = flowOf(emptyList())

    override fun observeReceipt(id: String): Flow<Receipt?> = flowOf(null)

    override suspend fun refreshPage(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String?
    ): ReceiptPage = error("Unexpected refreshPage")

    override suspend fun refreshPeriod(period: SelectedPeriod): Unit = error("Unexpected refreshPeriod")

    override suspend fun refreshReceipt(id: String): Unit = error("Unexpected refreshReceipt")

    override suspend fun loadReceipt(id: String): Receipt = error("Unexpected loadReceipt")

    override suspend fun saveReceipt(receipt: Receipt): Receipt = error("Unexpected saveReceipt")

    override suspend fun createReceipt(receipt: Receipt): Receipt = error("Unexpected createReceipt")

    override suspend fun deleteReceipt(id: String): Unit = error("Unexpected deleteReceipt")
}
