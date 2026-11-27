package com.nordix.chekly.receipt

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.nordix.chekly.R
import com.nordix.chekly.main.MainAction
import com.nordix.chekly.ui.theme.CheklyDimens

@Composable
internal fun AddReceiptScreen(
    onSave: (MainAction.SaveReceipt) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var shopName by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var photoUri by rememberSaveable { mutableStateOf<String?>(null) }
    val amountRub = amount.trim().toLongOrNull()?.takeIf { it > 0 }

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
            value = shopName,
            onValueChange = { shopName = it },
            label = { Text(stringResource(R.string.receipt_shop)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = category,
            onValueChange = { category = it },
            label = { Text(stringResource(R.string.receipt_category)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it },
            label = { Text(stringResource(R.string.receipt_amount)) },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true
        )
        ReceiptPhotoPicker(photoUri = photoUri, onPhotoChange = { photoUri = it })
        Button(
            onClick = {
                if (amountRub != null) {
                    onSave(MainAction.SaveReceipt(shopName.trim(), category.trim(), amountRub, photoUri))
                }
            },
            enabled = shopName.isNotBlank() && category.isNotBlank() && amountRub != null,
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
