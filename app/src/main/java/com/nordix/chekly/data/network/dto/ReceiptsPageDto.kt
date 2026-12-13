package com.nordix.chekly.data.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class ReceiptsPageDto(
    val items: List<ReceiptDto>,
    @SerialName("has_any_in_period") val hasAnyInPeriod: Boolean,
    @SerialName("total_spent_rub") val totalSpentRub: Long,
    @SerialName("next_cursor") val nextCursor: String? = null
)
