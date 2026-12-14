package com.nordix.chekly.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.nordix.chekly.data.local.entity.HistorySyncEntity
import com.nordix.chekly.data.local.entity.PendingReceiptChangeEntity
import com.nordix.chekly.data.local.entity.ReceiptDeletionEntity
import com.nordix.chekly.data.local.entity.PendingReceiptStatus
import com.nordix.chekly.data.local.entity.ReceiptEntity
import com.nordix.chekly.data.local.entity.ReceiptItemEntity
import com.nordix.chekly.data.local.entity.ReceiptWithItems
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class ReceiptDao {
    @Transaction
    @Query("SELECT * FROM receipts WHERE year = :year AND monthIndex = :monthIndex")
    abstract fun observeForPeriod(year: Int, monthIndex: Int): Flow<List<ReceiptWithItems>>

    @Transaction
    @Query("SELECT * FROM receipts WHERE id = :id")
    abstract fun observeReceipt(id: String): Flow<ReceiptWithItems?>

    @Query("SELECT * FROM history_sync WHERE year = :year AND monthIndex = :monthIndex AND category = :category AND sortOrder = :sortOrder")
    abstract suspend fun readSync(year: Int, monthIndex: Int, category: String, sortOrder: String): HistorySyncEntity?

    @Query("SELECT * FROM history_sync WHERE year = :year AND monthIndex = :monthIndex AND category = :category AND sortOrder = :sortOrder")
    abstract fun observeSync(year: Int, monthIndex: Int, category: String, sortOrder: String): Flow<HistorySyncEntity?>

    @Upsert
    protected abstract suspend fun writeSync(sync: HistorySyncEntity)

    @Query("UPDATE history_sync SET invalidated = 1 WHERE year = :year AND monthIndex = :monthIndex")
    protected abstract suspend fun invalidateSync(year: Int, monthIndex: Int)

    @Transaction
    @Query("SELECT * FROM receipts WHERE id = :id")
    protected abstract suspend fun readReceipt(id: String): ReceiptWithItems?

    @Query("SELECT receiptId, MAX(conflicted) AS conflicted FROM pending_receipt_changes GROUP BY receiptId")
    abstract fun observeChanges(): Flow<List<PendingReceiptStatus>>

    @Query("SELECT EXISTS(SELECT 1 FROM pending_receipt_changes WHERE receiptId = :id)")
    abstract suspend fun hasPendingChange(id: String): Boolean

    @Query("""SELECT * FROM pending_receipt_changes
        WHERE receiptId NOT IN (SELECT receiptId FROM pending_receipt_changes WHERE conflicted = 1)
        ORDER BY id""")
    abstract suspend fun pendingChanges(): List<PendingReceiptChangeEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM receipt_deletions WHERE receiptId = :id)")
    abstract suspend fun isDeleted(id: String): Boolean

    @Query("SELECT receiptId FROM receipt_deletions WHERE pending = 1")
    abstract suspend fun pendingDeletions(): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM receipt_deletions WHERE pending = 1 AND year = :year AND monthIndex = :monthIndex)")
    abstract suspend fun hasPendingDeletion(year: Int, monthIndex: Int): Boolean

    @Query("SELECT * FROM receipt_deletions WHERE receiptId = :id")
    protected abstract suspend fun readDeletion(id: String): ReceiptDeletionEntity?

    @Insert
    protected abstract suspend fun enqueueDeletion(deletion: ReceiptDeletionEntity)

    @Query("UPDATE receipt_deletions SET pending = 0 WHERE receiptId = :id")
    protected abstract suspend fun completeDeletion(id: String)

    @Query("DELETE FROM receipts WHERE id = :id")
    protected abstract suspend fun deleteReceipt(id: String)

    @Insert
    protected abstract suspend fun enqueue(change: PendingReceiptChangeEntity)

    @Query("DELETE FROM pending_receipt_changes WHERE id = :changeId")
    protected abstract suspend fun deleteChange(changeId: Long)

    @Query("UPDATE pending_receipt_changes SET conflicted = 1 WHERE id = :changeId")
    abstract suspend fun markConflict(changeId: Long)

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
        for (row in receipts) {
            val receipt = row.receipt
            if (isDeleted(receipt.id) || hasPendingChange(receipt.id) ||
                (versionOf(receipt.id) ?: 0L) > receipt.version
            ) continue
            replaceReceipt(row)
        }
    }

    @Transaction
    open suspend fun savePage(receipts: List<ReceiptWithItems>, sync: HistorySyncEntity) {
        saveAll(receipts)
        writeSync(sync)
    }

    @Transaction
    open suspend fun saveLocalChange(
        receipt: ReceiptWithItems,
        change: PendingReceiptChangeEntity
    ): ReceiptWithItems {
        if (isDeleted(receipt.receipt.id)) throw ReceiptRequestException(ReceiptRequestError.NotFound)
        val current = readReceipt(receipt.receipt.id)
        val saved = if (change.isCreation) {
            if (current != null) {
                if (current.receipt != receipt.receipt || current.items.sortedBy { it.position } != receipt.items) {
                    throw ReceiptRequestException(ReceiptRequestError.Conflict)
                }
                return current
            }
            receipt
        } else {
            if (current == null) throw ReceiptRequestException(ReceiptRequestError.NotFound)
            if (current.receipt.version != receipt.receipt.version) {
                throw ReceiptRequestException(ReceiptRequestError.Conflict)
            }
            receipt.copy(receipt = receipt.receipt.copy(version = receipt.receipt.version + 1))
        }
        replaceReceipt(saved)
        enqueue(change)
        invalidateSync(saved.receipt.year, saved.receipt.monthIndex)
        return saved
    }

    @Transaction
    open suspend fun confirmChange(changeId: Long, receipt: ReceiptWithItems) {
        deleteChange(changeId)
        saveAll(listOf(receipt))
        invalidateSync(receipt.receipt.year, receipt.receipt.monthIndex)
    }

    @Transaction
    open suspend fun deleteLocal(id: String): ReceiptDeletionEntity? {
        val receipt = readReceipt(id)?.receipt ?: return null
        val deletion = ReceiptDeletionEntity(id, receipt.year, receipt.monthIndex)
        enqueueDeletion(deletion)
        deleteReceipt(id)
        invalidateSync(receipt.year, receipt.monthIndex)
        return deletion
    }

    @Transaction
    open suspend fun confirmDeletion(id: String) {
        val deletion = readDeletion(id) ?: return
        completeDeletion(id)
        invalidateSync(deletion.year, deletion.monthIndex)
    }

    private suspend fun replaceReceipt(receipt: ReceiptWithItems) {
        writeReceipt(receipt.receipt)
        deleteItems(receipt.receipt.id)
        writeItems(receipt.items)
    }
}
