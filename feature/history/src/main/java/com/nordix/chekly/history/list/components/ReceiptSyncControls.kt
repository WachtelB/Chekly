package com.nordix.chekly.history.list.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.nordix.chekly.feature.history.R
import com.nordix.chekly.core.R as CoreR
import com.nordix.chekly.data.model.sync.ReceiptBudgetCheck
import com.nordix.chekly.data.model.sync.ReceiptSyncFailure
import com.nordix.chekly.data.model.sync.ReceiptSyncStage
import com.nordix.chekly.history.domain.HistoryBackgroundSyncState
import com.nordix.chekly.ui.theme.CheklyDimens

@Composable
internal fun ReceiptSyncControls(
    run: HistoryBackgroundSyncState?,
    onSync: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    var askedForNotifications by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onSync() }
    val stage = run?.stage
    val inProgress = when (stage) {
        ReceiptSyncStage.Queued, ReceiptSyncStage.Uploading, ReceiptSyncStage.Downloading,
        ReceiptSyncStage.CheckingBudget, ReceiptSyncStage.Retrying -> true
        else -> false
    }
    val message = when (stage) {
        ReceiptSyncStage.Queued -> R.string.receipt_sync_queued
        ReceiptSyncStage.Uploading -> R.string.receipt_sync_uploading
        ReceiptSyncStage.Downloading -> R.string.receipt_sync_downloading
        ReceiptSyncStage.CheckingBudget -> R.string.receipt_sync_checking_budget
        ReceiptSyncStage.Retrying -> R.string.receipt_sync_retrying
        ReceiptSyncStage.Succeeded -> CoreR.string.receipt_sync_done
        ReceiptSyncStage.Failed -> run.failure.toMessage()
        ReceiptSyncStage.Cancelled -> R.string.receipt_sync_cancelled
        null -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingXSmall)) {
        if (message != null) {
            Text(text = stringResource(message), style = MaterialTheme.typography.bodySmall)
        }
        if (stage == ReceiptSyncStage.Succeeded) {
            run.budget?.let { ReceiptBudgetSummary(it) }
        }
        if (inProgress) {
            OutlinedButton(onClick = onCancel) { Text(stringResource(CoreR.string.button_cancel)) }
        } else {
            val button = if (stage == ReceiptSyncStage.Failed) R.string.receipt_sync_retry else R.string.receipt_sync_run
            OutlinedButton(onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedForNotifications &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    askedForNotifications = true
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    onSync()
                }
            }) { Text(stringResource(button)) }
        }
    }
}

@Composable
private fun ReceiptBudgetSummary(budget: ReceiptBudgetCheck) {
    val limit = budget.limitRub
    val summary = if (limit == null) {
        stringResource(CoreR.string.receipt_sync_budget_no_limit, budget.spentRub)
    } else {
        stringResource(CoreR.string.receipt_sync_budget_summary, budget.spentRub, limit)
    }
    Text(text = summary, style = MaterialTheme.typography.bodySmall)
    if (budget.excessRub > 0) {
        Text(
            text = stringResource(CoreR.string.receipt_sync_budget_exceeded, budget.excessRub),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private fun ReceiptSyncFailure?.toMessage() = when (this) {
    ReceiptSyncFailure.Offline -> CoreR.string.history_error_offline
    ReceiptSyncFailure.Timeout -> CoreR.string.history_error_timeout
    ReceiptSyncFailure.Unauthorized -> CoreR.string.history_error_auth
    ReceiptSyncFailure.NotFound -> CoreR.string.history_error_not_found
    ReceiptSyncFailure.Conflict -> CoreR.string.receipt_sync_conflict
    ReceiptSyncFailure.InvalidData -> CoreR.string.history_error_invalid_data
    ReceiptSyncFailure.RateLimited -> CoreR.string.history_error_rate_limit
    ReceiptSyncFailure.BudgetUnavailable -> R.string.receipt_sync_budget_unavailable
    ReceiptSyncFailure.Unavailable, null -> CoreR.string.history_error_connection
}
