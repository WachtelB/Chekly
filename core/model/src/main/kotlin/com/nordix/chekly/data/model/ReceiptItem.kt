package com.nordix.chekly.data.model

import kotlinx.serialization.Serializable

@Serializable
data class ReceiptItem(
    val id: String,
    val name: String,
    val quantity: Int,
    val priceRub: Long
) {
    val totalRub: Long get() = quantity * priceRub
}
