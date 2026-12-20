package com.nordix.chekly.data.model

import androidx.annotation.StringRes
import com.nordix.chekly.core.R
import com.nordix.chekly.data.model.search.normalizeForSearch

enum class ReceiptCategory(
    val storedName: String,
    @StringRes val nameRes: Int
) {
    GROCERIES("Продукты", R.string.category_groceries),
    TRANSPORT("Транспорт", R.string.category_transport),
    CAFES("Кафе", R.string.category_cafes),
    ENTERTAINMENT("Развлечения", R.string.category_entertainment),
    OTHER("Разное", R.string.category_other);

    companion object {
        fun fromStoredName(name: String): ReceiptCategory? {
            val normalized = name.normalizeForSearch()
            return entries.find { it.storedName.normalizeForSearch() == normalized }
        }

        fun forReceipt(name: String): ReceiptCategory = fromStoredName(name) ?: OTHER

        fun matches(receiptCategory: String, selectedCategory: String): Boolean {
            val selected = fromStoredName(selectedCategory)
            return if (selected == null) {
                receiptCategory.normalizeForSearch() == selectedCategory.normalizeForSearch()
            } else {
                forReceipt(receiptCategory) == selected
            }
        }
    }
}
