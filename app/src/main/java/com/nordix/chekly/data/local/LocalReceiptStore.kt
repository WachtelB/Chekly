package com.nordix.chekly.data.local

import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptCache
import com.nordix.chekly.data.SelectedPeriod
import kotlinx.coroutines.flow.map

internal class LocalReceiptStore(private val dao: ReceiptDao) : ReceiptCache {
    override fun observeForPeriod(period: SelectedPeriod) =
        dao.observeForPeriod(period.year, period.monthIndex).map { rows -> rows.map { it.toDomain() } }

    override fun observeReceipt(id: String) = dao.observeReceipt(id).map { it?.toDomain() }

    suspend fun store(receipts: List<Receipt>) {
        dao.saveAll(receipts.map { it.toLocal() })
    }

    suspend fun readInOrder(ids: List<String>): List<Receipt> {
        val byId = dao.readByIds(ids).associateBy { it.receipt.id }
        return ids.mapNotNull { byId[it]?.toDomain() }
    }
}
