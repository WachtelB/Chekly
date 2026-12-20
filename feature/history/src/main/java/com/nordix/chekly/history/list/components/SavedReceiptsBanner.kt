package com.nordix.chekly.history.list.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nordix.chekly.feature.history.R
import com.nordix.chekly.core.R as CoreR
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.history.list.SavedReceiptsNotice
import com.nordix.chekly.ui.theme.CheklyDimens
import com.nordix.chekly.ui.receipt.messageResource

@Composable
internal fun SavedReceiptsBanner(
    notice: SavedReceiptsNotice,
    retryBlocked: Boolean,
    onRetry: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)
    ) {
        Text(stringResource(R.string.history_saved_receipts), style = MaterialTheme.typography.titleSmall)
        if (notice.stale) {
            Text(stringResource(CoreR.string.history_cache_stale), style = MaterialTheme.typography.bodySmall)
        }
        notice.error?.let { error ->
            val requiresToken = error == ReceiptRequestError.Unauthorized
            Text(stringResource(error.messageResource()), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = if (requiresToken) onSignIn else onRetry, enabled = !retryBlocked) {
                Text(stringResource(if (requiresToken) CoreR.string.history_sign_in_again else CoreR.string.button_retry))
            }
        }
    }
}
