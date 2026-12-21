package com.nordix.chekly.data.model

import com.nordix.chekly.data.model.search.normalizeForSearch

enum class ReceiptCategory(
    val storedName: String
) {
    GROCERIES("Продукты"),
    TRANSPORT("Транспорт"),
    CAFES("Кафе"),
    ENTERTAINMENT("Развлечения"),
    OTHER("Разное");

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
