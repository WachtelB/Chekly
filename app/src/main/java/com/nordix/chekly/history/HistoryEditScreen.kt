package com.nordix.chekly.history

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nordix.chekly.R
import com.nordix.chekly.data.ReceiptCategory
import androidx.compose.ui.unit.dp
import com.nordix.chekly.addreceipt.ReceiptPhotoPicker
import com.nordix.chekly.main.states.ErrorStateView
import com.nordix.chekly.ui.theme.CheklyDimens

@Composable
fun ReceiptEditScreenContainer(
    receiptId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: ReceiptEditViewModel = viewModel(key = "edit_$receiptId")
    viewModel.init(receiptId)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.onPhotoChange(receiptId, it.toString()) }
    }

    var showExitDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = state.hasUnsavedChanges) {
        showExitDialog = true
    }

    if (!state.receiptFound) {
        ErrorStateView(
            message = stringResource(R.string.receipt_edit_missing),
            onRetryClick = onBack,
            modifier = modifier
        )
        return
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text(stringResource(R.string.receipt_edit_discard_title)) },
            text = { Text(stringResource(R.string.receipt_edit_discard_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    viewModel.discardDraft(receiptId)
                    onBack()
                }) { Text(stringResource(R.string.button_leave)) }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) { Text(stringResource(R.string.button_stay)) }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(CheklyDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingMedium)
    ) {
        Text(
            text = stringResource(R.string.receipt_edit_title),
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = state.shopName,
            onValueChange = { viewModel.onShopNameChange(receiptId, it) },
            label = { Text(stringResource(R.string.receipt_shop)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        OutlinedTextField(
            value = state.shopAddress,
            onValueChange = { viewModel.onAddressChange(receiptId, it) },
            label = { Text(stringResource(R.string.receipt_shop_address)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        OutlinedTextField(
            value = state.category,
            onValueChange = { viewModel.onCategoryChange(receiptId, it) },
            label = {
                val categories = ReceiptCategory.entries.map { stringResource(it.nameRes) }
                Text(stringResource(R.string.receipt_category_options, categories.joinToString()))
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        state.photoUri?.let { ReceiptPhoto(it, Modifier.heightIn(max = 160.dp)) }
        ReceiptPhotoPicker(
            photoUri = state.photoUri,
            onPickPhoto = { photoPicker.launch(arrayOf("image/*")) },
            onRemovePhoto = { viewModel.onPhotoChange(receiptId, null) }
        )

        HorizontalDivider()

        Text(
            text = stringResource(R.string.receipt_item_count, state.items.size),
            style = MaterialTheme.typography.titleMedium
        )

        state.items.forEachIndexed { index, item ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(CheklyDimens.SpacingMedium),
                    verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.receipt_item_number, index + 1),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (state.items.size > 1) {
                            IconButton(onClick = { viewModel.onRemoveItem(receiptId, item.id) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.receipt_delete_item),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = item.name,
                        onValueChange = {
                            viewModel.onItemChange(receiptId, item.id, it, item.quantityText, item.priceText)
                        },
                        label = { Text(stringResource(R.string.receipt_item_name)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)
                    ) {
                        OutlinedTextField(
                            value = item.quantityText,
                            onValueChange = {
                                viewModel.onItemChange(receiptId, item.id, item.name, it, item.priceText)
                            },
                            label = { Text(stringResource(R.string.receipt_item_quantity)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = item.priceText,
                            onValueChange = {
                                viewModel.onItemChange(receiptId, item.id, item.name, item.quantityText, it)
                            },
                            label = { Text(stringResource(R.string.receipt_item_price)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1.3f),
                            singleLine = true
                        )
                    }

                    Text(
                        text = stringResource(R.string.receipt_item_subtotal, item.subtotalRub),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        OutlinedButton(
            onClick = { viewModel.onAddItem(receiptId) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text(
                text = stringResource(R.string.receipt_add_item),
                modifier = Modifier.padding(start = CheklyDimens.SpacingSmall)
            )
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = stringResource(R.string.receipt_total), style = MaterialTheme.typography.titleLarge)
            Text(
                text = stringResource(R.string.receipt_price_format, state.totalAmountRub),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        state.errorRes?.let { error ->
            Text(text = stringResource(error), color = MaterialTheme.colorScheme.error)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingMedium)
        ) {
            OutlinedButton(
                onClick = {
                    if (state.hasUnsavedChanges) showExitDialog = true else onBack()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.button_cancel))
            }
            Button(
                onClick = { viewModel.saveReceipt(receiptId, onSaved = onBack) },
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.button_save))
            }
        }

        Spacer(modifier = Modifier.height(CheklyDimens.SpacingLarge))
    }
}
