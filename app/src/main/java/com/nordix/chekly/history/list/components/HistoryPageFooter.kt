package com.nordix.chekly.history.list.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.nordix.chekly.R
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.history.list.HistoryNextPage
import com.nordix.chekly.ui.theme.CheklyDimens

@Composable
internal fun HistoryPageFooter(
    state: HistoryNextPage,
    retryBlocked: Boolean,
    onLoadMore: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = CheklyDimens.SpacingSmall),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)
    ) {
        when (state) {
            HistoryNextPage.Idle -> OutlinedButton(onClick = onLoadMore, enabled = !retryBlocked) {
                Text(stringResource(R.string.history_load_more))
            }
            HistoryNextPage.Loading -> CircularProgressIndicator()
            is HistoryNextPage.Error -> {
                val requiresToken = state.error == ReceiptRequestError.Unauthorized
                Text(
                    text = stringResource(state.error.messageResource()),
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                OutlinedButton(onClick = if (requiresToken) onSignIn else onLoadMore, enabled = !retryBlocked) {
                    Text(stringResource(if (requiresToken) R.string.history_sign_in_again else R.string.history_retry_page))
                }
            }
        }
    }
}

@StringRes
internal fun ReceiptRequestError.messageResource(): Int = when (this) {
    ReceiptRequestError.Unauthorized -> R.string.history_error_auth
    ReceiptRequestError.NotFound -> R.string.history_error_not_found
    ReceiptRequestError.Conflict -> R.string.history_error_conflict
    is ReceiptRequestError.RateLimited -> R.string.history_error_rate_limit
    ReceiptRequestError.Timeout -> R.string.history_error_timeout
    ReceiptRequestError.Offline -> R.string.history_error_offline
    ReceiptRequestError.Unavailable -> R.string.history_error_connection
    ReceiptRequestError.InvalidData -> R.string.history_error_invalid_data
}
