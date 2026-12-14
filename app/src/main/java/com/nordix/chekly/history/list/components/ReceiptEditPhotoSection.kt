package com.nordix.chekly.history.list.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nordix.chekly.addreceipt.ReceiptPhotoPicker
import com.nordix.chekly.history.photo.ReceiptPhoto

private const val IMAGE_MIME_TYPE = "image/*"
private val photoPreviewHeight = 160.dp

@Composable
internal fun ReceiptEditPhotoSection(photoUri: String?, enabled: Boolean, onPhotoChange: (String?) -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { onPhotoChange(it.toString()) }
    }
    photoUri?.let { ReceiptPhoto(it, Modifier.heightIn(max = photoPreviewHeight)) }
    ReceiptPhotoPicker(
        photoUri = photoUri,
        enabled = enabled,
        onPickPhoto = { picker.launch(arrayOf(IMAGE_MIME_TYPE)) },
        onRemovePhoto = { onPhotoChange(null) }
    )
}
