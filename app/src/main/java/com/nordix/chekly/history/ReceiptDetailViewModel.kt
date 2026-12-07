package com.nordix.chekly.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptCache
import com.nordix.chekly.data.ReceiptDetailsDataSource
import com.nordix.chekly.data.ReceiptRequestError
import com.nordix.chekly.data.ReceiptRequestException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal sealed interface ReceiptDetailState {
    data object Loading : ReceiptDetailState
    data class Content(val receipt: Receipt) : ReceiptDetailState
    data class Error(val error: ReceiptRequestError) : ReceiptDetailState
}

internal class ReceiptDetailViewModel(
    private val receipts: ReceiptDetailsDataSource,
    private val onTokenChanged: (String) -> Unit = {},
    private val receiptCache: ReceiptCache? = null
) : ViewModel() {
    private val _state = MutableStateFlow<ReceiptDetailState>(ReceiptDetailState.Loading)
    val state = _state.asStateFlow()
    private var loadJob: Job? = null

    fun load(id: String) {
        loadJob?.cancel()
        _state.value = ReceiptDetailState.Loading
        loadJob = viewModelScope.launch {
            val saved = receiptCache?.observeReceipt(id)?.first()
            if (saved != null) _state.value = ReceiptDetailState.Content(saved)
            _state.value = try {
                ReceiptDetailState.Content(receipts.loadReceipt(id))
            } catch (failure: ReceiptRequestException) {
                if (saved != null && (failure.error == ReceiptRequestError.Unavailable || failure.error == ReceiptRequestError.Timeout)) {
                    ReceiptDetailState.Content(saved)
                } else {
                    ReceiptDetailState.Error(failure.error)
                }
            }
        }
    }

    fun updateToken(token: String) = onTokenChanged(token)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as CheklyApplication
                ReceiptDetailViewModel(application.historyReceipts, application::updateHistoryToken, application.historyCache)
            }
        }
    }
}
