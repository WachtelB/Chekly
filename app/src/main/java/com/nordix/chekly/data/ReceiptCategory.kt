package com.nordix.chekly.data

import androidx.annotation.StringRes
import com.nordix.chekly.R

enum class ReceiptCategory(
    val storedName: String,
    @StringRes val nameRes: Int
) {
    GROCERIES("Продукты", R.string.category_groceries),
    TRANSPORT("Транспорт", R.string.category_transport),
    CAFES("Кафе", R.string.category_cafes),
    ENTERTAINMENT("Развлечения", R.string.category_entertainment);

    companion object {
        fun fromStoredName(name: String): ReceiptCategory? = entries.find { it.storedName == name }
    }
}
