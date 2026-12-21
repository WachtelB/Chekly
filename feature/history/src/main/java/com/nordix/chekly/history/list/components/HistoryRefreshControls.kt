package com.nordix.chekly.history.list.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nordix.chekly.feature.history.R
import com.nordix.chekly.history.list.HistoryListResult
import com.nordix.chekly.history.list.HistoryUiState
import com.nordix.chekly.ui.theme.CheklyDimens
import java.util.Date
import android.text.format.DateFormat

@Composable
internal fun HistoryRefreshControls(state: HistoryUiState, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingXSmall)) {
        state.lastSyncedAtMillis?.let { millis ->
            val date = Date(millis)
            Text(
                text = stringResource(
                    R.string.history_last_sync,
                    DateFormat.getDateFormat(context).format(date),
                    DateFormat.getTimeFormat(context).format(date)
                ),
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (state.sortSaveFailed) {
            Text(stringResource(R.string.history_sort_save_error), color = MaterialTheme.colorScheme.error)
        }
        if (state.result !is HistoryListResult.Error && state.result != HistoryListResult.Offline &&
            state.savedReceipts?.error == null
        ) {
            OutlinedButton(onClick = onRefresh, enabled = !state.refreshing && !state.retryBlocked) {
                Text(stringResource(if (state.refreshing) R.string.history_refreshing else R.string.history_refresh))
            }
        }
    }
}
