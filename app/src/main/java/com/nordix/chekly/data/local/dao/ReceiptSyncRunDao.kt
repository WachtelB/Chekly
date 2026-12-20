package com.nordix.chekly.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.nordix.chekly.data.local.entity.ReceiptSyncRunEntity
import com.nordix.chekly.data.model.sync.ReceiptSyncFailure
import com.nordix.chekly.data.model.sync.ReceiptSyncStage
import kotlinx.coroutines.flow.Flow

@Dao
internal interface ReceiptSyncRunDao {
    @Query("SELECT * FROM receipt_sync_runs ORDER BY requestedAtMillis DESC, rowid DESC LIMIT 1")
    fun observeLatest(): Flow<ReceiptSyncRunEntity?>

    @Query("SELECT * FROM receipt_sync_runs ORDER BY requestedAtMillis DESC, rowid DESC LIMIT 1")
    suspend fun latest(): ReceiptSyncRunEntity?

    @Query("SELECT * FROM receipt_sync_runs WHERE workId = :workId")
    suspend fun find(workId: String): ReceiptSyncRunEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(run: ReceiptSyncRunEntity)

    @Upsert
    suspend fun save(run: ReceiptSyncRunEntity)

    @Query("UPDATE receipt_sync_runs SET stage = :stage, failure = NULL WHERE workId = :workId")
    suspend fun updateStage(workId: String, stage: ReceiptSyncStage)

    @Query("""
        UPDATE receipt_sync_runs SET budgetSpentRub = :spentRub, budgetLimitRub = :limitRub
        WHERE workId = :workId AND stage = :expectedStage
    """)
    suspend fun saveBudget(
        workId: String,
        spentRub: Long,
        limitRub: Long?,
        expectedStage: ReceiptSyncStage = ReceiptSyncStage.CheckingBudget
    ): Int

    @Query("""
        UPDATE receipt_sync_runs SET stage = :stage, failure = :failure
        WHERE workId = :workId AND stage = :expectedStage
    """)
    suspend fun finishBudgetCheck(
        workId: String,
        stage: ReceiptSyncStage,
        failure: ReceiptSyncFailure? = null,
        expectedStage: ReceiptSyncStage = ReceiptSyncStage.CheckingBudget
    )
}
