package com.nordix.chekly.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.data.HistoryReceiptRepository
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptRequestError
import com.nordix.chekly.data.ReceiptRequestException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

internal sealed interface ReceiptDetailState {
    data object Loading : ReceiptDetailState
    data class Content(val receipt: Receipt, val stale: Boolean = false) : ReceiptDetailState
    data class Error(val error: ReceiptRequestError) : ReceiptDetailState
}

internal class ReceiptDetailViewModel(
    private val receipts: HistoryReceiptRepository,
    private val onTokenChanged: (String) -> Unit = {}
) : ViewModel() {
    private val _state = MutableStateFlow<ReceiptDetailState>(ReceiptDetailState.Loading)
    val state = _state.asStateFlow()
    private var loadJob: Job? = null

    fun load(id: String) {
        loadJob?.cancel()
        _state.value = ReceiptDetailState.Loading
        loadJob = viewModelScope.launch {
            combine(receipts.observeReceipt(id), refreshError(id)) { receipt, error ->
                when {
                    receipt != null && error != ReceiptRequestError.Unauthorized &&
                        error != ReceiptRequestError.NotFound -> ReceiptDetailState.Content(receipt, stale = error != null)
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
        if (failure !is ReceiptRequestException) throw failure
        emit(failure.error)
    }

    fun updateToken(token: String) = onTokenChanged(token)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as CheklyApplication
                ReceiptDetailViewModel(application.historyReceipts, application::updateHistoryToken)
            }
        }
    }
}
