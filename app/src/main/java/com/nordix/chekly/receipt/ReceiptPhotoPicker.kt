package com.nordix.chekly.receipt

import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.nordix.chekly.R

@Composable
internal fun ReceiptPhotoPicker(
    photoUri: String?,
    onPhotoChange: (String?) -> Unit
) {
    val context = LocalContext.current
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val imageTypes = arrayOf("image/*")
    val permissions = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(READ_MEDIA_IMAGES)
        else -> arrayOf(READ_EXTERNAL_STORAGE)
    }

    val openPhoto = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPhotoChange(uri.toString())
    }
    val requestAccess = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        permissionDenied = grants.values.none { it }
        if (!permissionDenied) openPhoto.launch(imageTypes)
    }

    Text(
        text = stringResource(
            if (photoUri == null) R.string.receipt_photo_hint else R.string.receipt_photo_attached
        ),
        style = MaterialTheme.typography.bodyMedium
    )
    OutlinedButton(
        onClick = {
            val hasAccess = permissions.any { permission ->
                ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            }
            if (hasAccess) {
                permissionDenied = false
                openPhoto.launch(imageTypes)
            } else {
                requestAccess.launch(permissions)
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(if (photoUri == null) R.string.receipt_photo_add else R.string.receipt_photo_replace))
    }
    if (photoUri != null) {
        TextButton(onClick = { onPhotoChange(null) }) {
            Text(stringResource(R.string.receipt_photo_remove))
        }
    }
    if (permissionDenied) {
        Text(
            text = stringResource(R.string.receipt_photo_permission_denied),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
}
