package com.nordix.chekly.budget

import com.nordix.chekly.data.model.ReceiptCategory

internal sealed interface BudgetAction {
    data class SelectRange(val range: BudgetRange) : BudgetAction
    data class SelectWeek(val index: Int) : BudgetAction
    data object AddLimit : BudgetAction
    data class EditLimit(val category: ReceiptCategory) : BudgetAction
    data class SelectCategory(val category: ReceiptCategory) : BudgetAction
    data class ChangeAmount(val amount: String) : BudgetAction
    data object SaveLimit : BudgetAction
    data object RemoveLimit : BudgetAction
    data object CloseEditor : BudgetAction
}
