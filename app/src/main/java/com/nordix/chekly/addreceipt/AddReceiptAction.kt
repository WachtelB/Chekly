package com.nordix.chekly.addreceipt

internal sealed interface AddReceiptAction {
    data class ShopNameChanged(val value: String) : AddReceiptAction
    data class CategoryChanged(val value: String) : AddReceiptAction
    data class AmountChanged(val value: String) : AddReceiptAction
    data object PickPhoto : AddReceiptAction
    data object RemovePhoto : AddReceiptAction
}
