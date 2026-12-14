package com.nordix.chekly.history.list.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nordix.chekly.R
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.main.states.ErrorStateView
import kotlinx.coroutines.delay

@Composable
internal fun ReceiptLoadErrorView(
    error: ReceiptRequestError,
    onRetry: () -> Unit,
    onTokenChanged: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showTokenDialog by remember { mutableStateOf(false) }
    val retryEnabled = rememberReceiptRetryEnabled(error)
    val (message, button, action) = when (error) {
        ReceiptRequestError.NotFound -> Triple(R.string.receipt_not_found, R.string.receipt_back, onBack)
        ReceiptRequestError.Unauthorized -> Triple(error.messageResource(), R.string.history_sign_in_again, { showTokenDialog = true })
        else -> Triple(error.messageResource(), R.string.button_retry, onRetry)
    }

    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        ErrorStateView(
            message = stringResource(message),
            buttonText = stringResource(button),
            buttonEnabled = retryEnabled,
            onRetryClick = action,
            modifier = Modifier.weight(1f)
        )
        if (error != ReceiptRequestError.NotFound) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.receipt_back)) }
        }
    }
    if (showTokenDialog) {
        HistoryTokenDialog(
            onConfirm = { token ->
                showTokenDialog = false
                onTokenChanged(token)
                onRetry()
            },
            onDismiss = { showTokenDialog = false }
        )
    }
}

@Composable
internal fun rememberReceiptRetryEnabled(error: ReceiptRequestError?): Boolean {
    var enabled by remember(error) { mutableStateOf(error !is ReceiptRequestError.RateLimited) }
    LaunchedEffect(error) {
        if (error is ReceiptRequestError.RateLimited) {
            delay(error.retryAfter)
            enabled = true
        }
    }
    return enabled
}
