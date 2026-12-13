package com.nordix.chekly.data.local

import androidx.room.Entity
import com.nordix.chekly.data.model.HistorySync
import com.nordix.chekly.data.model.ReceiptPage

@Entity(tableName = "history_sync", primaryKeys = ["year", "monthIndex", "category", "sortOrder"])
internal data class HistorySyncEntity(
    val year: Int,
    val monthIndex: Int,
    val category: String,
    val sortOrder: String,
    val syncedAtMillis: Long,
    val invalidated: Boolean = false,
    val hasAnyInPeriod: Boolean,
    val totalSpentRub: Long,
    val nextCursor: String?
) {
    fun toDomain() = HistorySync(ReceiptPage(hasAnyInPeriod, totalSpentRub, nextCursor), syncedAtMillis, invalidated)
}
