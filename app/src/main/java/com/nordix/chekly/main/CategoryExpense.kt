package com.nordix.chekly.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.ui.theme.CategoryColors

@Immutable
data class CategoryExpense(
    val name: String,
    val amountRub: Long,
    val color: Color
)

@Composable
internal fun categoryLabel(storedName: String): String =
    ReceiptCategory.fromStoredName(storedName)?.let { stringResource(it.nameRes) } ?: storedName

fun colorForCategory(category: String): Color = when (ReceiptCategory.forReceipt(category)) {
    ReceiptCategory.GROCERIES -> CategoryColors.Groceries
    ReceiptCategory.TRANSPORT -> CategoryColors.Transport
    ReceiptCategory.CAFES -> CategoryColors.Cafes
    ReceiptCategory.ENTERTAINMENT -> CategoryColors.Entertainment
    ReceiptCategory.OTHER -> CategoryColors.Other
}

fun calculateCategoryExpenses(receipts: List<Receipt>): List<CategoryExpense> {
    return receipts
        .groupBy { ReceiptCategory.forReceipt(it.category).storedName }
        .map { (categoryName, items) ->
            CategoryExpense(
                name = categoryName,
                amountRub = items.sumOf { it.amountRub },
                color = colorForCategory(categoryName)
            )
        }
        .sortedByDescending { it.amountRub }
}
