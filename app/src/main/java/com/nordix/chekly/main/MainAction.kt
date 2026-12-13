package com.nordix.chekly.main

sealed interface MainAction {
    data class TabSelected(val tab: AppTab) : MainAction
    data object PrevMonthClick : MainAction
    data object NextMonthClick : MainAction
    data object OpenMonthPicker : MainAction
    data object DismissMonthPicker : MainAction
    data class SelectPeriod(val monthName: String, val year: Int) : MainAction
    data class ReceiptClicked(val receiptId: String) : MainAction
    data object SeeAllClick : MainAction
    data object AddReceiptClick : MainAction
    data class SaveReceipt(
        val shopName: String,
        val category: String,
        val amountRub: Long,
        val photoUri: String?
    ) : MainAction
    data object ProfileClick : MainAction
    data object Retry : MainAction
    data object MessageShown : MainAction
}
