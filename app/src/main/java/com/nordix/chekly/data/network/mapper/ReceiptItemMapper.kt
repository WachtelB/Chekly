package com.nordix.chekly.data.network.mapper

import com.nordix.chekly.data.model.ReceiptItem
import com.nordix.chekly.data.network.dto.ReceiptItemDto

internal object ReceiptItemMapper {
    fun toDto(item: ReceiptItem): ReceiptItemDto = with(item) {
        ReceiptItemDto(id, name, quantity, priceRub)
    }

    fun toDomain(dto: ReceiptItemDto): ReceiptItem = with(dto) {
        ReceiptItem(id, name, quantity, priceRub)
    }
}
