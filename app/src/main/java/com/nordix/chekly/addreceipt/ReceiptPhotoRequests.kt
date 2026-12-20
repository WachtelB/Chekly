package com.nordix.chekly.addreceipt

import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal class ReceiptPhotoRequests(private val activity: ComponentActivity) {
    private val viewModel by activity.viewModels<AddReceiptViewModel> { AddReceiptViewModel.Factory }

    private val permissions = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(READ_MEDIA_IMAGES)
        else -> arrayOf(READ_EXTERNAL_STORAGE)
    }

    private val requestPermission = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        viewModel.onPermissionResult(grants.values.any { it })
    }

    private val openPicker = activity.registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.onPhotoPicked(uri?.toString())
    }

    fun onPermission() {
        viewModel.onAction(AddReceiptAction.PickPhoto)
    }

    fun observe() {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.map { it.photoStep }.distinctUntilChanged().collect { step ->
                    when (step) {
                        ReceiptPhotoStep.CheckPermission -> {
                            val granted = permissions.any { permission ->
                                ContextCompat.checkSelfPermission(activity, permission) ==
                                    PackageManager.PERMISSION_GRANTED
                            }
                            viewModel.onPermissionChecked(granted)
                        }
                        ReceiptPhotoStep.RequestPermission -> {
                            viewModel.onPhotoRequestLaunched()
                            requestPermission.launch(permissions)
                        }
                        ReceiptPhotoStep.OpenPicker -> {
                            viewModel.onPhotoRequestLaunched()
                            try {
                                openPicker.launch(arrayOf("image/*"))
                            } catch (_: ActivityNotFoundException) {
                                viewModel.onPhotoPicked(null)
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}
