package com.nordix.chekly.data.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class UpdateReceiptDto(
    @SerialName("shop_name") val shopName: String,
    @SerialName("shop_address") val shopAddress: String,
    val category: String,
    val items: List<ReceiptItemDto>,
    val version: Long
)
