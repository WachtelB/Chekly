package com.nordix.chekly.history.detail

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.sync.ReceiptSyncStatus
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.repository.ReceiptPhotoRepository
import com.nordix.chekly.data.repository.ReceiptRepository
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

internal class ReceiptDetailViewModel(
    private val receipts: ReceiptRepository,
    private val photos: ReceiptPhotoRepository,
    private val onTokenChanged: (String) -> Unit = {}
) : ViewModel() {
    private val _state = MutableStateFlow<ReceiptDetailState>(ReceiptDetailState.Loading)
    val state = _state.asStateFlow()
    private val _deleteState = MutableStateFlow(ReceiptDeleteState.Idle)
    val deleteState = _deleteState.asStateFlow()
    private var loadedId: String? = null
    private var loadJob: Job? = null

    fun openReceipt(id: String) {
        if (loadedId != id) load(id)
    }

    fun load(id: String) {
        loadedId = id
        loadJob?.cancel()
        _state.value = ReceiptDetailState.Loading
        loadJob = viewModelScope.launch {
            combine(
                receipts.observeReceipt(id), refreshError(id), photos.updates, receipts.observeSyncStatuses()
            ) { receipt, error, revision, statuses ->
                val syncStatus = statuses[id] ?: ReceiptSyncStatus.Synced
                val serverRejected = error == ReceiptRequestError.Unauthorized || error == ReceiptRequestError.NotFound
                when {
                    receipt != null && (!serverRejected || syncStatus != ReceiptSyncStatus.Synced) -> ReceiptDetailState.Content(
                            receipt = receipt,
                            stale = error != null,
                            photoUri = photos.find(id),
                            photoRevision = revision,
                            syncStatus = syncStatus
                        )
                    error != null -> ReceiptDetailState.Error(error)
                    else -> ReceiptDetailState.Loading
                }
            }.collect { _state.value = it }
        }
    }

    private fun refreshError(id: String) = flow<ReceiptRequestError?> {
        emit(null)
        receipts.refreshReceipt(id)
    }.catch { failure ->
        if (failure !is IOException) throw failure
        emit((failure as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable)
    }

    fun deleteReceipt() {
        val content = state.value as? ReceiptDetailState.Content ?: return
        if (deleteState.value == ReceiptDeleteState.Deleting || deleteState.value == ReceiptDeleteState.Deleted) return
        _deleteState.value = ReceiptDeleteState.Deleting
        viewModelScope.launch {
            val id = content.receipt.id
            try {
                receipts.deleteReceipt(id)
            } catch (_: IOException) {
                _deleteState.value = ReceiptDeleteState.Failed
                return@launch
            }
            try {
                photos.save(id, null)
            } catch (_: IOException) {
                Log.w("ReceiptDetail", "Could not remove receipt photo")
            }
            _deleteState.value = ReceiptDeleteState.Deleted
        }
    }

    fun updateToken(token: String) = onTokenChanged(token)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as CheklyApplication
                ReceiptDetailViewModel(application.receipts, application.receiptPhotos, application::updateHistoryToken)
            }
        }
    }
}
