package com.nordix.chekly.history.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nordix.chekly.R
import com.nordix.chekly.core.R as CoreR
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.sync.ReceiptSyncStatus
import com.nordix.chekly.history.photo.ReceiptPhoto
import com.nordix.chekly.ui.receipt.ReceiptLoadErrorView
import com.nordix.chekly.ui.state.LoadingStateView
import com.nordix.chekly.ui.theme.CheklyDimens

@Composable
fun ReceiptDetailScreenContainer(
    receiptId: String,
    allowEdit: Boolean,
    onEditClick: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: ReceiptDetailViewModel = viewModel(key = "detail_$receiptId", factory = ReceiptDetailViewModel.Factory)
    LaunchedEffect(receiptId) {
        viewModel.openReceipt(receiptId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val deletion by viewModel.deleteState.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable(receiptId) { mutableStateOf(false) }

    LaunchedEffect(deletion) {
        if (deletion == ReceiptDeleteState.Deleted) onBackClick()
    }
    if (deletion == ReceiptDeleteState.Deleting || deletion == ReceiptDeleteState.Deleted) {
        LoadingStateView(modifier)
        return
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.receipt_delete_title)) },
            text = { Text(stringResource(R.string.receipt_delete_confirmation)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.deleteReceipt()
                }) { Text(stringResource(R.string.receipt_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(CoreR.string.button_cancel)) }
            }
        )
    }
    when (val result = state) {
        ReceiptDetailState.Loading -> LoadingStateView(modifier)
        is ReceiptDetailState.Content -> ReceiptDetailScreen(
            receipt = result.receipt,
            stale = result.stale,
            photoUri = result.photoUri,
            photoRevision = result.photoRevision,
            syncStatus = result.syncStatus,
            allowEdit = allowEdit,
            deleteFailed = deletion == ReceiptDeleteState.Failed,
            onEditClick = { onEditClick(receiptId) },
            onDeleteClick = { confirmDelete = true },
            onBackClick = onBackClick,
            modifier = modifier
        )
        is ReceiptDetailState.Error -> ReceiptLoadErrorView(
            error = result.error,
            onRetry = { viewModel.load(receiptId) },
            onTokenChanged = viewModel::updateToken,
            onBack = onBackClick,
            modifier = modifier
        )
    }
}

@Composable
private fun ReceiptDetailScreen(
    receipt: Receipt,
    stale: Boolean,
    photoUri: String?,
    photoRevision: Long,
    syncStatus: ReceiptSyncStatus,
    allowEdit: Boolean,
    deleteFailed: Boolean,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(CheklyDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingMedium)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(CoreR.string.receipt_back)
                )
            }
            Text(
                text = stringResource(R.string.receipt_details_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            if (allowEdit) {
                Button(onClick = onEditClick) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Text(
                        text = stringResource(R.string.receipt_edit),
                        modifier = Modifier.padding(start = CheklyDimens.SpacingSmall)
                    )
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.receipt_delete)
                    )
                }
            }
        }

        if (deleteFailed) {
            Text(
                stringResource(R.string.receipt_delete_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        val notice = when (syncStatus) {
            ReceiptSyncStatus.Conflict -> CoreR.string.receipt_sync_conflict
            ReceiptSyncStatus.Pending -> R.string.receipt_sync_pending
            ReceiptSyncStatus.Synced -> if (stale) CoreR.string.history_cache_stale else null
        }
        notice?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(CheklyDimens.CardPadding),
                verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)) {
                        Text(text = receipt.shopName, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = stringResource(R.string.receipt_category_date, receipt.category, receipt.dateText),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.receipt_address_format, receipt.shopAddress),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (photoUri != null) {
                    item { ReceiptPhoto(photoUri, revision = photoRevision) }
                }

                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = CheklyDimens.SpacingSmall))
                    Text(
                        text = stringResource(R.string.receipt_items_count, receipt.items.size),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                items(receipt.items, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.receipt_item_quantity, item.name, item.quantity),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.receipt_rubles, item.totalRub),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = CheklyDimens.SpacingSmall))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.receipt_total_label), style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = stringResource(R.string.receipt_rubles, receipt.amountRub),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
