package com.nordix.chekly.history.photo

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nordix.chekly.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val MAX_PHOTO_EDGE = 1280
private const val MAX_VIEWER_PHOTO_EDGE = 3200

@Composable
internal fun ReceiptPhoto(photoUri: String, modifier: Modifier = Modifier, revision: Long = 0L) {
    val resolver = LocalContext.current.contentResolver
    var showViewer by rememberSaveable(photoUri) { mutableStateOf(false) }
    val preview by produceState<PhotoPreview>(PhotoPreview.Loading, photoUri, revision) {
        value = PhotoPreview.Loading
        val bitmap = withContext(Dispatchers.IO) { resolver.readPhoto(Uri.parse(photoUri), MAX_PHOTO_EDGE) }
        value = bitmap?.let { PhotoPreview.Available(it) } ?: PhotoPreview.Unavailable
    }

    when (val result = preview) {
        PhotoPreview.Loading -> Unit
        PhotoPreview.Unavailable -> Text(
            text = stringResource(R.string.receipt_photo_unavailable),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        is PhotoPreview.Available -> {
            Image(
                bitmap = result.bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.receipt_photo_preview),
                contentScale = ContentScale.Fit,
                modifier = modifier.fillMaxWidth().heightIn(max = 320.dp).clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.receipt_photo_open),
                    onClick = { showViewer = true }
                )
            )
            if (showViewer) {
                val photo by produceState(result.bitmap, photoUri, revision) {
                    val fullPhoto = withContext(Dispatchers.IO) {
                        resolver.readPhoto(Uri.parse(photoUri), MAX_VIEWER_PHOTO_EDGE)
                    }
                    if (fullPhoto != null) value = fullPhoto
                }
                ReceiptPhotoViewer(photo, onClose = { showViewer = false })
            }
        }
    }
}

private sealed interface PhotoPreview {
    data object Loading : PhotoPreview
    data object Unavailable : PhotoPreview
    data class Available(val bitmap: Bitmap) : PhotoPreview
}

private fun ContentResolver.readPhoto(uri: Uri, maxEdge: Int): Bitmap? {
    val file = if (uri.scheme == ContentResolver.SCHEME_FILE) {
        val path = uri.path?.takeIf { it.isNotBlank() } ?: return null
        File(path)
    } else null

    return try {
        if (Build.VERSION.SDK_INT >= 28) {
            val source = if (file != null) {
                ImageDecoder.createSource(file)
            } else {
                ImageDecoder.createSource(this, uri)
            }
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height, maxEdge))
            }
        } else {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            options.inJustDecodeBounds = false
            options.inSampleSize = sampleSize(options.outWidth, options.outHeight, maxEdge)
            openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}

private fun sampleSize(width: Int, height: Int, maxEdge: Int): Int {
    val edge = maxOf(width, height)
    var sample = 1
    while (edge / sample > maxEdge) sample *= 2
    return sample
}
