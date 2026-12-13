package com.nordix.chekly.addreceipt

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nordix.chekly.R
import com.nordix.chekly.main.MainAction
import com.nordix.chekly.ui.theme.CheklyDimens

@Composable
internal fun AddReceiptScreenContainer(
    visible: Boolean,
    onPermission: () -> Unit,
    onSave: (MainAction.SaveReceipt) -> Unit,
    onCancel: () -> Unit,
    viewModel: AddReceiptViewModel = viewModel()
) {
    LaunchedEffect(visible) {
        if (!visible) viewModel.reset()
    }

    if (visible) {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        AddReceiptScreen(
            state = state,
            onAction = viewModel::onAction,
            onPermission = onPermission,
            onSave = { viewModel.saveAction()?.let(onSave) },
            onCancel = onCancel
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
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(CheklyDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingMedium)
    ) {
        Text(
            text = stringResource(R.string.button_add_receipt),
            style = MaterialTheme.typography.headlineSmall
        )
        OutlinedTextField(
            value = state.shopName,
            onValueChange = { onAction(AddReceiptAction.ShopNameChanged(it)) },
            label = { Text(stringResource(R.string.receipt_shop)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = state.category,
            onValueChange = { onAction(AddReceiptAction.CategoryChanged(it)) },
            label = { Text(stringResource(R.string.receipt_category)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = state.amount,
            onValueChange = { onAction(AddReceiptAction.AmountChanged(it)) },
            label = { Text(stringResource(R.string.receipt_amount)) },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true
        )
        ReceiptPhotoPicker(
            photoUri = state.photoUri,
            permissionDenied = state.photoPermissionDenied,
            enabled = state.photoStep == ReceiptPhotoStep.Idle,
            onPickPhoto = onPermission,
            onRemovePhoto = { onAction(AddReceiptAction.RemovePhoto) }
        )
        Button(
            onClick = onSave,
            enabled = state.canSave,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.receipt_save))
        }
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.button_cancel))
        }
    }
}
