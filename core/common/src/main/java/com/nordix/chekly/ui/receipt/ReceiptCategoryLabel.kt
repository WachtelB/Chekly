package com.nordix.chekly.ui.receipt

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nordix.chekly.data.model.ReceiptCategory

@Composable
fun categoryLabel(storedName: String): String =
    ReceiptCategory.fromStoredName(storedName)?.let { stringResource(it.nameRes) } ?: storedName
