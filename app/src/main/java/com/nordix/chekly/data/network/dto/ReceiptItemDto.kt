package com.nordix.chekly.data.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class ReceiptItemDto(
    val id: String,
    val name: String,
    val quantity: Int,
    @SerialName("price_rub") val priceRub: Long
)
