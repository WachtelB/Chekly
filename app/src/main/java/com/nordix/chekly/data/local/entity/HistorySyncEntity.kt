package com.nordix.chekly.data.local.entity

import androidx.room.Entity
import com.nordix.chekly.data.model.search.HistorySync
import com.nordix.chekly.data.model.search.ReceiptPage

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
