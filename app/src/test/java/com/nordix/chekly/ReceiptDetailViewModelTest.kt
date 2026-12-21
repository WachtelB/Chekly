package com.nordix.chekly

import androidx.lifecycle.viewModelScope
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.sampleReceipts
import com.nordix.chekly.history.detail.ReceiptDetailState
import com.nordix.chekly.history.detail.ReceiptDetailViewModel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiptDetailViewModelTest {
    @Test
    fun openingSameReceiptKeepsStateAndExplicitRetryStillLoadsIt() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val receipt = sampleReceipts.first()
        var requests = 0
        val repository = object : FakeReceiptRepository() {
            override fun observeReceipt(id: String) = flowOf(receipt.takeIf { it.id == id })

            override suspend fun refreshReceipt(id: String) {
                requests++
                if (id != receipt.id) throw IOException()
            }
        }
        val details = ReceiptDetailViewModel(repository, FakeReceiptPhotoRepository(), FakeHistoryConnection)
        try {
            details.openReceipt(receipt.id)
            runCurrent()
            assertEquals(ReceiptDetailState.Content(receipt), details.state.value)

            details.openReceipt(receipt.id)
            runCurrent()
            assertEquals(1, requests)
            assertEquals(ReceiptDetailState.Content(receipt), details.state.value)

            details.load(receipt.id)
            runCurrent()
            assertEquals(2, requests)

            details.openReceipt("unknown")
            runCurrent()
            assertEquals(ReceiptDetailState.Error(ReceiptRequestError.Unavailable), details.state.value)
        } finally {
            details.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
