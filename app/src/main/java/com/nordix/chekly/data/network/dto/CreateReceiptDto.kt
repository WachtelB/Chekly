package com.nordix.chekly.data.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class CreateReceiptDto(
    val id: String,
    @SerialName("shop_name") val shopName: String,
    @SerialName("shop_address") val shopAddress: String,
    val category: String,
    @SerialName("date_text") val dateText: String,
    @SerialName("purchased_at") val purchasedAt: String,
    @SerialName("month_index") val monthIndex: Int,
    val year: Int,
    val items: List<ReceiptItemDto>
)
