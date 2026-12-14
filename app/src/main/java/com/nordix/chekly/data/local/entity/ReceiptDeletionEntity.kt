package com.nordix.chekly.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "receipt_deletions")
internal data class ReceiptDeletionEntity(
    @PrimaryKey val receiptId: String,
    val year: Int,
    val monthIndex: Int,
    val pending: Boolean = true
)
