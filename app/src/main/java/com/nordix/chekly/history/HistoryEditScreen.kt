package com.nordix.chekly.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.LaunchedEffect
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
import com.nordix.chekly.data.model.ReceiptRequestError
import com.nordix.chekly.history.components.ReceiptEditFeedback
import com.nordix.chekly.history.components.ReceiptEditPhotoSection
import com.nordix.chekly.history.components.ReceiptLoadErrorView
import com.nordix.chekly.history.components.rememberReceiptRetryEnabled
import com.nordix.chekly.main.states.LoadingStateView
import com.nordix.chekly.ui.theme.CheklyDimens

@Composable
fun ReceiptEditScreenContainer(
    receiptId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: ReceiptEditViewModel = viewModel(key = "edit_$receiptId", factory = ReceiptEditViewModel.Factory)
    LaunchedEffect(receiptId) { viewModel.openReceipt(receiptId) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val state = when (val result = uiState) {
        ReceiptEditUiState.Loading -> {
            LoadingStateView(modifier)
            return
        }
        is ReceiptEditUiState.LoadError -> {
            ReceiptLoadErrorView(
                error = result.error,
                onRetry = { viewModel.loadReceipt(receiptId) },
                onTokenChanged = viewModel::updateToken,
                onBack = onBack,
                modifier = modifier
            )
            return
        }
        is ReceiptEditUiState.Ready -> result
    }

    val draft = state.draft
    val busy = state.save.isBusy
    val saveError = (state.save as? ReceiptSaveState.Failed)?.error
    val retryEnabled = rememberReceiptRetryEnabled(saveError)
    val save = { viewModel.saveReceipt(onBack) }

    var showExitDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = state.hasUnsavedChanges || busy) {
        if (!busy) showExitDialog = true
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("Выйти без сохранения?") },
            text = { Text("Введённые изменения чека будут потеряны.") },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    viewModel.discardDraft()
                    onBack()
                }) { Text("Выйти") }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) { Text("Остаться") }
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
            text = "Редактирование чека",
            style = MaterialTheme.typography.headlineSmall
        )

        ReceiptEditPhotoSection(state.photoUri, !busy, viewModel::onPhotoChange)

        OutlinedTextField(
            value = draft.shopName,
            onValueChange = viewModel::onShopNameChange,
            enabled = !busy,
            label = { Text("Магазин") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        OutlinedTextField(
            value = draft.shopAddress,
            onValueChange = viewModel::onAddressChange,
            enabled = !busy,
            label = { Text("Адрес магазина") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        OutlinedTextField(
            value = draft.category,
            onValueChange = viewModel::onCategoryChange,
            enabled = !busy,
            label = { Text("Категория (Продукты, Кафе, Транспорт, Развлечения)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        HorizontalDivider()

        Text(
            text = "Позиции в чеке (${draft.items.size}):",
            style = MaterialTheme.typography.titleMedium
        )

        draft.items.forEachIndexed { index, item ->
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
                            text = "Позиция #${index + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (draft.items.size > 1) {
                            IconButton(onClick = { viewModel.onRemoveItem(item.id) }, enabled = !busy) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Удалить позицию",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = item.name,
                        onValueChange = {
                            viewModel.onItemChange(item.id, it, item.quantityText, item.priceText)
                        },
                        enabled = !busy,
                        label = { Text("Название товара") },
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
                                viewModel.onItemChange(item.id, item.name, it, item.priceText)
                            },
                            enabled = !busy,
                            label = { Text("Кол-во (шт.)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = item.priceText,
                            onValueChange = {
                                viewModel.onItemChange(item.id, item.name, item.quantityText, it)
                            },
                            enabled = !busy,
                            label = { Text("Цена за 1 шт. (₽)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1.3f),
                            singleLine = true
                        )
                    }

                    Text(
                        text = "Сумма: ${item.subtotalRub} ₽",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        OutlinedButton(
            onClick = viewModel::onAddItem,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text(
                text = "Добавить позицию",
                modifier = Modifier.padding(start = CheklyDimens.SpacingSmall)
            )
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "ИТОГО:", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "${draft.totalAmountRub} ₽",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        ReceiptEditFeedback(state.save, viewModel, save)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingMedium)
        ) {
            OutlinedButton(
                onClick = {
                    if (state.hasUnsavedChanges) showExitDialog = true else onBack()
                },
                enabled = !busy,
                modifier = Modifier.weight(1f)
            ) {
                Text("Отмена")
            }
            Button(
                onClick = save,
                enabled = !busy && retryEnabled && state.save !is ReceiptSaveState.Conflict &&
                    saveError != ReceiptRequestError.Unauthorized && saveError != ReceiptRequestError.NotFound,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (saveError == null) "Сохранить" else stringResource(R.string.button_retry))
            }
        }

        Spacer(modifier = Modifier.height(CheklyDimens.SpacingLarge))
    }
}
