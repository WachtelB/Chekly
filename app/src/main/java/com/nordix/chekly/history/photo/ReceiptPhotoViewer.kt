package com.nordix.chekly.history.photo

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nordix.chekly.R
import com.nordix.chekly.ui.theme.CheklyDimens

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 5f
private const val ZOOM_STEP = 1.5f

@Composable
internal fun ReceiptPhotoViewer(bitmap: Bitmap, onClose: () -> Unit) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(MIN_SCALE) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    fun transform(zoomChange: Float, pan: Offset = Offset.Zero, anchor: Offset? = null) {
        if (viewport.width <= 0 || viewport.height <= 0 || image.width <= 0 || image.height <= 0) return

        val newScale = (scale * zoomChange).coerceIn(MIN_SCALE, MAX_SCALE)
        val ratio = newScale / scale
        val center = Offset(viewport.width / 2f, viewport.height / 2f)
        val anchorOffset = (anchor ?: center) - center
        val newOffset = offset * ratio + anchorOffset * (1f - ratio) + pan
        val fitScale = minOf(viewport.width.toFloat() / image.width, viewport.height.toFloat() / image.height)
        val maxX = ((image.width * fitScale * newScale - viewport.width) / 2f).coerceAtLeast(0f)
        val maxY = ((image.height * fitScale * newScale - viewport.height) / 2f).coerceAtLeast(0f)

        scale = newScale
        offset = Offset(newOffset.x.coerceIn(-maxX, maxX), newOffset.y.coerceIn(-maxY, maxY))
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            Column {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.receipt_photo_close))
                    }
                    Text(
                        text = stringResource(R.string.receipt_photo_preview),
                        modifier = Modifier.weight(1f).padding(start = CheklyDimens.SpacingXSmall),
                        style = MaterialTheme.typography.titleMedium
                    )
                    IconButton(onClick = { transform(1f / ZOOM_STEP) }, enabled = scale > MIN_SCALE) {
                        Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.receipt_photo_zoom_out))
                    }
                    IconButton(onClick = { transform(ZOOM_STEP) }, enabled = scale < MAX_SCALE) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.receipt_photo_zoom_in))
                    }
                }
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()
                        .onSizeChanged {
                            viewport = it
                            transform(1f)
                        }
                        .pointerInput(image) {
                            detectTransformGestures { centroid, pan, zoom, _ -> transform(zoom, pan, centroid) }
                        }
                ) {
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                    )
                }
            }
        }
    }
}
