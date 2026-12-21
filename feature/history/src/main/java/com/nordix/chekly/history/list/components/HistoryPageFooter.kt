package com.nordix.chekly.history.list.components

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
import com.nordix.chekly.feature.history.R
import com.nordix.chekly.core.R as CoreR
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.history.list.HistoryNextPage
import com.nordix.chekly.ui.receipt.messageResource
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
                    Text(stringResource(if (requiresToken) CoreR.string.history_sign_in_again else R.string.history_retry_page))
                }
            }
        }
    }
}

