package com.nordix.chekly.data.network.mapper

import com.nordix.chekly.data.model.MONTHS_PER_YEAR
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.network.dto.CreateReceiptDto
import com.nordix.chekly.data.network.dto.ReceiptDto
import com.nordix.chekly.data.network.dto.UpdateReceiptDto

internal object ReceiptMapper {
    fun toUpdateDto(receipt: Receipt): UpdateReceiptDto = UpdateReceiptDto(
        shopName = receipt.shopName,
        shopAddress = receipt.shopAddress,
        category = receipt.category,
        items = receipt.items.map(ReceiptItemMapper::toDto),
        version = receipt.version
    )

    fun toCreateDto(receipt: Receipt): CreateReceiptDto = CreateReceiptDto(
        id = receipt.id,
        shopName = receipt.shopName,
        shopAddress = receipt.shopAddress,
        category = receipt.category,
        dateText = receipt.dateText,
        purchasedAt = receipt.purchasedAt
            ?: throw ReceiptRequestException(ReceiptRequestError.InvalidData),
        monthIndex = receipt.monthIndex,
        year = receipt.year,
        items = receipt.items.map(ReceiptItemMapper::toDto)
    )

    fun toDomain(dto: ReceiptDto): Receipt = with(dto) {
        if (id.isBlank() || shopName.isBlank() || monthIndex !in 0 until MONTHS_PER_YEAR || version < 1 ||
            items.any { it.id.isBlank() || it.quantity <= 0 || it.priceRub < 0 }
        ) {
            throw ReceiptRequestException(ReceiptRequestError.InvalidData)
        }
        Receipt(
            id = id,
            shopName = shopName,
            shopAddress = shopAddress,
            category = category,
            dateText = dateText,
            monthIndex = monthIndex,
            year = year,
            items = items.map(ReceiptItemMapper::toDomain),
            version = version,
            purchasedAt = purchasedAt
        )
    }
}
