package com.nordix.chekly.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptItem

@Entity(tableName = "receipts", indices = [Index(value = ["year", "monthIndex"])])
internal data class ReceiptEntity(
    @PrimaryKey val id: String,
    val shopName: String,
    val shopAddress: String,
    val category: String,
    val dateText: String,
    val monthIndex: Int,
    val year: Int,
    val version: Long
)

@Entity(
    tableName = "receipt_items",
    primaryKeys = ["receiptId", "id"],
    foreignKeys = [ForeignKey(
        entity = ReceiptEntity::class,
        parentColumns = ["id"],
        childColumns = ["receiptId"],
        onDelete = ForeignKey.CASCADE
    )]
)
internal data class ReceiptItemEntity(
    val receiptId: String,
    val id: String,
    val position: Int,
    val name: String,
    val quantity: Int,
    val priceRub: Long
)

internal data class ReceiptWithItems(
    @Embedded val receipt: ReceiptEntity,
    @Relation(parentColumn = "id", entityColumn = "receiptId") val items: List<ReceiptItemEntity>
) {
    fun toDomain() = Receipt(
        id = receipt.id,
        shopName = receipt.shopName,
        shopAddress = receipt.shopAddress,
        category = receipt.category,
        dateText = receipt.dateText,
        monthIndex = receipt.monthIndex,
        year = receipt.year,
        items = items.sortedBy { it.position }.map { ReceiptItem(it.id, it.name, it.quantity, it.priceRub) },
        version = receipt.version
    )
}

internal fun Receipt.toLocal() = ReceiptWithItems(
    receipt = ReceiptEntity(id, shopName, shopAddress, category, dateText, monthIndex, year, version),
    items = items.mapIndexed { position, item ->
        ReceiptItemEntity(id, item.id, position, item.name, item.quantity, item.priceRub)
    }
)
