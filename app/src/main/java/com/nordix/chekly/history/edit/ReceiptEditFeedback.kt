package com.nordix.chekly.history.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nordix.chekly.R
import com.nordix.chekly.data.model.MAX_RECEIPT_AMOUNT_RUB
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.ui.receipt.HistoryTokenDialog
import com.nordix.chekly.ui.receipt.messageResource
import com.nordix.chekly.ui.receipt.rememberReceiptRetryEnabled
import com.nordix.chekly.ui.theme.CheklyDimens
import com.nordix.chekly.core.R as CoreR

@Composable
internal fun ReceiptEditFeedback(state: ReceiptSaveState, viewModel: ReceiptEditViewModel, onSave: () -> Unit) {
    var tokenRetry by remember { mutableStateOf<(() -> Unit)?>(null) }
    when (state) {
        ReceiptSaveState.Idle -> Unit
        ReceiptSaveState.Saving, ReceiptSaveState.LoadingLatest -> LinearProgressIndicator()
        ReceiptSaveState.PhotoFailed -> Text(
            stringResource(R.string.receipt_photo_edit_error),
            color = MaterialTheme.colorScheme.error
        )
        is ReceiptSaveState.InvalidInput -> Text(
            text = stringResource(state.messageRes, MAX_RECEIPT_AMOUNT_RUB),
            color = MaterialTheme.colorScheme.error
        )
        is ReceiptSaveState.Failed -> {
            Text(stringResource(state.error.editMessageResource()), color = MaterialTheme.colorScheme.error)
            if (state.error == ReceiptRequestError.Unauthorized) {
                OutlinedButton(onClick = { tokenRetry = onSave }) { Text(stringResource(CoreR.string.history_sign_in_again)) }
            }
        }
        is ReceiptSaveState.Conflict -> {
            Text(stringResource(R.string.receipt_conflict), color = MaterialTheme.colorScheme.error)
            state.loadError?.let { Text(stringResource(it.editMessageResource()), color = MaterialTheme.colorScheme.error) }
            val retryEnabled = rememberReceiptRetryEnabled(state.loadError)
            val needsToken = state.loadError == ReceiptRequestError.Unauthorized
            OutlinedButton(
                onClick = { if (needsToken) tokenRetry = viewModel::loadLatest else viewModel.loadLatest() },
                enabled = retryEnabled
            ) {
                Text(stringResource(if (needsToken) CoreR.string.history_sign_in_again else R.string.receipt_load_latest))
            }
        }
        is ReceiptSaveState.ReviewLatest -> ReceiptConflictDialog(state.receipt, viewModel)
    }
    tokenRetry?.let { retry ->
        HistoryTokenDialog(
            onConfirm = { token ->
                tokenRetry = null
                viewModel.updateToken(token)
                retry()
            },
            onDismiss = { tokenRetry = null }
        )
    }
}

private fun ReceiptRequestError.editMessageResource(): Int =
    if (this == ReceiptRequestError.NotFound) CoreR.string.receipt_not_found else messageResource()

@Composable
private fun ReceiptConflictDialog(latest: Receipt, viewModel: ReceiptEditViewModel) {
    AlertDialog(
        onDismissRequest = viewModel::dismissLatest,
        title = { Text(stringResource(R.string.receipt_latest)) },
        text = {
            Column(
                Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)
            ) {
                Text(latest.shopName)
                Text(latest.shopAddress)
                Text(latest.category)
                latest.items.forEach { item -> Text("${item.name} × ${item.quantity} — ${item.totalRub} ₽") }
                Text(stringResource(R.string.receipt_conflict_hint))
            }
        },
        confirmButton = {
            TextButton(onClick = { viewModel.resolveConflict(keepDraft = true) }) {
                Text(stringResource(R.string.receipt_keep_draft))
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.resolveConflict(keepDraft = false) }) {
                Text(stringResource(R.string.receipt_replace_draft))
            }
        }
    )
}
