package com.nordix.chekly.data.network

import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptItem
import com.nordix.chekly.data.ReceiptRequestError
import com.nordix.chekly.data.ReceiptRequestException
import com.nordix.chekly.data.ReceiptSearchResponse
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class ReceiptsPageDto(
    val items: List<ReceiptDto>,
    @SerialName("has_any_in_period") val hasAnyInPeriod: Boolean,
    @SerialName("total_spent_rub") val totalSpentRub: Long,
    @SerialName("next_cursor") val nextCursor: String? = null
)

@Serializable
internal data class ReceiptDto(
    val id: String,
    @SerialName("shop_name") val shopName: String,
    @SerialName("shop_address") val shopAddress: String,
    val category: String,
    @SerialName("date_text") val dateText: String,
    @SerialName("month_index") val monthIndex: Int,
    val year: Int,
    val items: List<ReceiptItemDto>,
    val version: Long = 1L
)

@Serializable
internal data class ReceiptItemDto(
    val id: String,
    val name: String,
    val quantity: Int,
    @SerialName("price_rub") val priceRub: Long
)

@Serializable
internal data class UpdateReceiptDto(
    @SerialName("shop_name") val shopName: String,
    @SerialName("shop_address") val shopAddress: String,
    val category: String,
    val items: List<ReceiptItemDto>,
    val version: Long
)

internal fun Receipt.toUpdateDto() = UpdateReceiptDto(
    shopName = shopName,
    shopAddress = shopAddress,
    category = category,
    items = items.map { ReceiptItemDto(it.id, it.name, it.quantity, it.priceRub) },
    version = version
)

internal fun ReceiptsPageDto.toDomain(): ReceiptSearchResponse {
    if (totalSpentRub < 0 || nextCursor?.isBlank() == true) {
        throw ReceiptRequestException(ReceiptRequestError.InvalidData)
    }
    return ReceiptSearchResponse(items.map { it.toDomain() }, hasAnyInPeriod, totalSpentRub, nextCursor)
}

internal fun ReceiptDto.toDomain(): Receipt {
    if (id.isBlank() || shopName.isBlank() || monthIndex !in 0..11 || version < 1 ||
        items.any { it.id.isBlank() || it.quantity <= 0 || it.priceRub < 0 } ||
        items.map { it.id }.toSet().size != items.size
    ) {
        throw ReceiptRequestException(ReceiptRequestError.InvalidData)
    }
    return Receipt(
        id = id,
        shopName = shopName,
        shopAddress = shopAddress,
        category = category,
        dateText = dateText,
        monthIndex = monthIndex,
        year = year,
        items = items.map { ReceiptItem(it.id, it.name, it.quantity, it.priceRub) },
        version = version
    )
}
