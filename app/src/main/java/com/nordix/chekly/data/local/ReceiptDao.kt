package com.nordix.chekly.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class ReceiptDao {
    @Transaction
    @Query("SELECT * FROM receipts WHERE year = :year AND monthIndex = :monthIndex")
    abstract fun observeForPeriod(year: Int, monthIndex: Int): Flow<List<ReceiptWithItems>>

    @Transaction
    @Query("SELECT * FROM receipts WHERE id = :id")
    abstract fun observeReceipt(id: String): Flow<ReceiptWithItems?>

    @Transaction
    @Query("SELECT * FROM receipts WHERE id IN (:ids)")
    abstract suspend fun readByIds(ids: List<String>): List<ReceiptWithItems>

    @Query("SELECT version FROM receipts WHERE id = :id")
    protected abstract suspend fun versionOf(id: String): Long?

    @Upsert
    protected abstract suspend fun writeReceipt(receipt: ReceiptEntity)

    @Query("DELETE FROM receipt_items WHERE receiptId = :id")
    protected abstract suspend fun deleteItems(id: String)

    @Insert
    protected abstract suspend fun writeItems(items: List<ReceiptItemEntity>)

    @Transaction
    open suspend fun saveAll(receipts: List<ReceiptWithItems>) {
        for ((receipt, items) in receipts) {
            if ((versionOf(receipt.id) ?: 0L) > receipt.version) continue
            writeReceipt(receipt)
            deleteItems(receipt.id)
            writeItems(items)
        }
    }
}
