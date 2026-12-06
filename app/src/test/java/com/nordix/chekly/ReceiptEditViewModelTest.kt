package com.nordix.chekly

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptDetailsDataSource
import com.nordix.chekly.data.ReceiptRequestError
import com.nordix.chekly.data.ReceiptRequestException
import com.nordix.chekly.data.sampleReceipts
import com.nordix.chekly.history.ReceiptEditUiState
import com.nordix.chekly.history.ReceiptEditViewModel
import com.nordix.chekly.history.ReceiptSaveState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiptEditViewModelTest {
    @Test
    fun conflictPreservesDraftAndRequiresExplicitRetryWithCurrentVersion() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val receipts = TestReceipts()
        val state = SavedStateHandle()
        val editor = ReceiptEditViewModel(state, receipts)
        var successfulSaves = 0

        try {
            editor.openReceipt(receipts.current.id)
            runCurrent()
            editor.onShopNameChange("Мой черновик")
            receipts.current = receipts.current.copy(shopName = "Версия сервера", version = 2)
            editor.saveReceipt { successfulSaves++ }
            runCurrent()

            var current = editor.uiState.value as ReceiptEditUiState.Ready
            assertEquals(ReceiptSaveState.Conflict(), current.save)
            assertEquals("Мой черновик", current.draft.shopName)
            assertEquals(1L, current.draft.version)

            editor.loadLatest()
            runCurrent()
            current = editor.uiState.value as ReceiptEditUiState.Ready
            assertEquals(ReceiptSaveState.ReviewLatest(receipts.current), current.save)
            assertEquals("Мой черновик", current.draft.shopName)
            editor.resolveConflict(keepDraft = true)
            assertEquals(0, successfulSaves)

            editor.saveReceipt { successfulSaves++ }
            runCurrent()
            assertEquals(listOf(1L, 2L), receipts.attemptedVersions)
            assertEquals("Мой черновик", receipts.current.shopName)
            assertEquals(3L, receipts.current.version)
            assertEquals(1, successfulSaves)
        } finally {
            editor.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private class TestReceipts : ReceiptDetailsDataSource {
        var current = sampleReceipts.first()
        val attemptedVersions = mutableListOf<Long>()

        override suspend fun loadReceipt(id: String) = current

        override suspend fun saveReceipt(receipt: Receipt): Receipt {
            attemptedVersions.add(receipt.version)
            if (receipt.version != current.version) throw ReceiptRequestException(ReceiptRequestError.Conflict)
            current = receipt.copy(version = current.version + 1)
            return current
        }
    }
}
