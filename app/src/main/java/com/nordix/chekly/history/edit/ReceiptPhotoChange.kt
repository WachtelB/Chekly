package com.nordix.chekly.history.edit

import kotlinx.serialization.Serializable

@Serializable
internal sealed interface ReceiptPhotoChange {
    @Serializable
    data object Unchanged : ReceiptPhotoChange

    @Serializable
    data object Remove : ReceiptPhotoChange

    @Serializable
    data class Replace(val uri: String) : ReceiptPhotoChange
}
