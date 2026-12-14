package com.nordix.chekly.addreceipt

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nordix.chekly.R
import com.nordix.chekly.history.photo.ReceiptPhoto

@Composable
internal fun ReceiptPhotoPicker(
    photoUri: String?,
    permissionDenied: Boolean = false,
    enabled: Boolean = true,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit
) {
    if (photoUri == null) {
        Text(stringResource(R.string.receipt_photo_hint), style = MaterialTheme.typography.bodyMedium)
    } else {
        ReceiptPhoto(photoUri)
    }
    OutlinedButton(
        onClick = onPickPhoto,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(if (photoUri == null) R.string.receipt_photo_add else R.string.receipt_photo_replace))
    }
    if (photoUri != null) {
        TextButton(onClick = onRemovePhoto, enabled = enabled) {
            Text(stringResource(R.string.receipt_photo_remove))
        }
    }
    if (permissionDenied && photoUri == null) {
        Text(
            text = stringResource(R.string.receipt_photo_permission_denied),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
}
