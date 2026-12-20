package com.nordix.chekly.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.nordix.chekly.data.model.sync.ReceiptSyncFailure
import com.nordix.chekly.data.model.sync.ReceiptSyncStage

@Entity(tableName = "receipt_sync_runs")
internal data class ReceiptSyncRunEntity(
    @PrimaryKey val workId: String,
    val monthIndex: Int,
    val year: Int,
    val requestedAtMillis: Long,
    val stage: ReceiptSyncStage = ReceiptSyncStage.Queued,
    val attempt: Int = 0,
    val failure: ReceiptSyncFailure? = null,
    val budgetSpentRub: Long? = null,
    val budgetLimitRub: Long? = null
)
