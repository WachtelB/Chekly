package com.nordix.chekly.ui.receipt

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nordix.chekly.core.R
import com.nordix.chekly.data.model.ReceiptCategory

@Composable
fun categoryLabel(storedName: String): String =
    ReceiptCategory.fromStoredName(storedName)?.let { categoryLabel(it) } ?: storedName

@Composable
fun categoryLabel(category: ReceiptCategory): String = stringResource(
    when (category) {
        ReceiptCategory.GROCERIES -> R.string.category_groceries
        ReceiptCategory.TRANSPORT -> R.string.category_transport
        ReceiptCategory.CAFES -> R.string.category_cafes
        ReceiptCategory.ENTERTAINMENT -> R.string.category_entertainment
        ReceiptCategory.OTHER -> R.string.category_other
    }
)
