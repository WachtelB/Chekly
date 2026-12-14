package com.nordix.chekly.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nordix.chekly.data.model.sync.PendingReceiptChange
import kotlinx.serialization.json.Json

@Entity(
    tableName = "pending_receipt_changes",
    foreignKeys = [ForeignKey(
        entity = ReceiptEntity::class,
        parentColumns = ["id"],
        childColumns = ["receiptId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("receiptId")]
)
internal data class PendingReceiptChangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val receiptId: String,
    val payload: String,
    val isCreation: Boolean,
    val conflicted: Boolean = false
) {
    fun toDomain() = PendingReceiptChange(id, Json.decodeFromString(payload), isCreation)
}
