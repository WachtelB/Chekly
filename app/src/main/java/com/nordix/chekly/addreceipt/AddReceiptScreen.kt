package com.nordix.chekly.addreceipt

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nordix.chekly.R
import com.nordix.chekly.core.R as CoreR
import com.nordix.chekly.data.model.MAX_RECEIPT_AMOUNT_RUB
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.ui.receipt.HistoryTokenDialog
import com.nordix.chekly.ui.receipt.messageResource
import com.nordix.chekly.ui.receipt.rememberReceiptRetryEnabled
import com.nordix.chekly.ui.theme.CheklyDimens

@Composable
internal fun AddReceiptScreenContainer(
    onPermission: () -> Unit,
    onSaved: (Receipt) -> Unit,
    onCancel: () -> Unit,
    viewModel: AddReceiptViewModel = viewModel(
        viewModelStoreOwner = checkNotNull(LocalActivity.current as? ComponentActivity),
        factory = AddReceiptViewModel.Factory
    )
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val cancel = {
        val current = viewModel.uiState.value
        if (!current.isSaving) {
            if (current.createdReceipt != null) {
                viewModel.finishWithoutPhoto()
            } else {
                viewModel.reset()
                onCancel()
            }
        }
    }
    BackHandler(onBack = cancel)
    LaunchedEffect(state.savedReceipt) {
        state.savedReceipt?.let { receipt ->
            viewModel.reset()
            onSaved(receipt)
        }
    }

    var showTokenDialog by remember { mutableStateOf(false) }
    AddReceiptScreen(state, viewModel::onAction, onPermission, viewModel::save, cancel) {
        showTokenDialog = true
    }
    if (showTokenDialog) {
        HistoryTokenDialog(
            onConfirm = {
                showTokenDialog = false
                viewModel.updateToken(it)
            },
            onDismiss = { showTokenDialog = false }
        )
    }
}

@Composable
private fun AddReceiptScreen(
    state: AddReceiptUiState,
    onAction: (AddReceiptAction) -> Unit,
    onPermission: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onSignIn: () -> Unit
) {
    val retryEnabled = rememberReceiptRetryEnabled(state.saveError)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(CheklyDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingMedium)
    ) {
        Text(
            text = stringResource(CoreR.string.button_add_receipt),
            style = MaterialTheme.typography.headlineSmall
        )
        OutlinedTextField(
            value = state.shopName,
            onValueChange = { onAction(AddReceiptAction.ShopNameChanged(it)) },
            label = { Text(stringResource(R.string.receipt_shop)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isSaving && state.createdReceipt == null
        )
        OutlinedTextField(
            value = state.category,
            onValueChange = { onAction(AddReceiptAction.CategoryChanged(it)) },
            label = { Text(stringResource(R.string.receipt_category)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isSaving && state.createdReceipt == null
        )
        OutlinedTextField(
            value = state.amount,
            onValueChange = { onAction(AddReceiptAction.AmountChanged(it)) },
            label = { Text(stringResource(R.string.receipt_amount)) },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = state.amount.isNotBlank() && state.amountRub == null,
            supportingText = if (state.amount.isNotBlank() && state.amountRub == null) {
                { Text(stringResource(R.string.receipt_amount_invalid, MAX_RECEIPT_AMOUNT_RUB)) }
            } else null,
            singleLine = true,
            enabled = !state.isSaving && state.createdReceipt == null
        )
        ReceiptPhotoPicker(
            photoUri = state.photoUri,
            permissionDenied = state.photoPermissionDenied,
            enabled = !state.isSaving && state.photoStep == ReceiptPhotoStep.Idle,
            onPickPhoto = onPermission,
            onRemovePhoto = { onAction(AddReceiptAction.RemovePhoto) }
        )
        state.saveError?.let { error ->
            Text(stringResource(error.messageResource()), color = MaterialTheme.colorScheme.error)
            if (error == ReceiptRequestError.Unauthorized) {
                OutlinedButton(onClick = onSignIn) {
                    Text(stringResource(CoreR.string.history_sign_in_again))
                }
            }
        }
        if (state.photoSaveError) {
            Text(stringResource(R.string.receipt_photo_save_error), color = MaterialTheme.colorScheme.error)
        }
        if (state.createdReceipt == null || state.photoUri != null) {
            Button(
                onClick = onSave,
                enabled = state.canSave && retryEnabled && state.saveError != ReceiptRequestError.Unauthorized,
                modifier = Modifier.fillMaxWidth()
            ) {
                val label = when {
                    state.isSaving -> R.string.receipt_creating
                    state.createdReceipt != null -> R.string.receipt_save_photo
                    else -> R.string.receipt_save
                }
                Text(stringResource(label))
            }
        }
        OutlinedButton(
            onClick = onCancel,
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(if (state.createdReceipt == null) CoreR.string.button_cancel else R.string.receipt_finish_without_photo))
        }
    }
}
