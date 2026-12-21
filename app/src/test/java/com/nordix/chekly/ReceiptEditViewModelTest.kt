package com.nordix.chekly

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.sampleReceipts
import com.nordix.chekly.history.edit.EditableReceiptItem
import com.nordix.chekly.history.edit.ReceiptEditUiState
import com.nordix.chekly.history.edit.ReceiptEditViewModel
import com.nordix.chekly.history.edit.ReceiptSaveState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiptEditViewModelTest {
    @Test
    fun changingOnlyThePhotoKeepsTheServerVersion() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val receipts = TestReceipts()
        val uri = "content://photos/new"
        val photos = FakeReceiptPhotoRepository("file:///receipt-original")
        val editor = ReceiptEditViewModel(SavedStateHandle(), receipts, photos, FakeHistoryConnection)

        try {
            editor.openReceipt(receipts.current.id)
            runCurrent()
            editor.onPhotoChange(uri)
            assertTrue((editor.uiState.value as ReceiptEditUiState.Ready).hasUnsavedChanges)
            assertEquals("file:///receipt-original", photos.photo)
            editor.discardDraft()
            editor.loadReceipt(receipts.current.id)
            runCurrent()
            assertEquals("file:///receipt-original", (editor.uiState.value as ReceiptEditUiState.Ready).photoUri)
            editor.onPhotoChange(uri)
            editor.saveReceipt { }
            runCurrent()
            assertEquals(uri, photos.photo)

            editor.onPhotoChange(null)
            editor.saveReceipt { }
            runCurrent()
            assertNull(photos.photo)
            assertTrue(receipts.attemptedVersions.isEmpty())
        } finally {
            editor.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun retryAfterPhotoFailureDoesNotSendTheReceiptAgain() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val receipts = TestReceipts()
        val uri = "content://photos/new"
        val photos = FakeReceiptPhotoRepository().apply { failSave = true }
        val editor = ReceiptEditViewModel(SavedStateHandle(), receipts, photos, FakeHistoryConnection)

        try {
            editor.openReceipt(receipts.current.id)
            runCurrent()
            editor.onShopNameChange("Обновлённый магазин")
            editor.onPhotoChange(uri)
            editor.saveReceipt { }
            runCurrent()
            assertEquals(ReceiptSaveState.PhotoFailed, (editor.uiState.value as ReceiptEditUiState.Ready).save)
            assertEquals("Обновлённый магазин", receipts.current.shopName)
            assertNull(photos.photo)

            photos.failSave = false
            editor.saveReceipt { }
            runCurrent()
            assertEquals(uri, photos.photo)
            assertEquals(listOf(1L), receipts.attemptedVersions)
        } finally {
            editor.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun conflictPreservesDraftAndRequiresExplicitRetryWithCurrentVersion() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val receipts = TestReceipts()
        val state = SavedStateHandle()
        val editor = ReceiptEditViewModel(state, receipts, FakeReceiptPhotoRepository(), FakeHistoryConnection)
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

    @Test
    fun linePriceCannotOverflow() {
        val item = EditableReceiptItem("1", "Товар", "2", Long.MAX_VALUE.toString())

        assertEquals(0L, item.subtotalRub)
        assertNull(item.toReceiptItem())
    }

    private class TestReceipts : FakeReceiptRepository() {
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
