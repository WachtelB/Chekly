package com.nordix.chekly

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.addreceipt.AddReceiptAction
import com.nordix.chekly.addreceipt.AddReceiptUiState
import com.nordix.chekly.addreceipt.AddReceiptViewModel
import com.nordix.chekly.addreceipt.ReceiptPhotoStep
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AddReceiptViewModelTest {
    private val photoUri = "content://photos/receipt"

    @Test
    fun failedReceiptCreationLeavesNoPhotoOnDisk() = withEditor { editor, receipts, photos ->
        receipts.failCreation = true
        editor.save()
        runCurrent()

        assertEquals(ReceiptRequestError.Unavailable, editor.uiState.value.saveError)
        assertNull(photos.photo)
        editor.onAction(AddReceiptAction.ShopNameChanged("Другой магазин"))
        assertNull(editor.uiState.value.saveError)
    }

    @Test
    fun retryAfterPhotoFailureSavesOnlyThePhoto() = withEditor { editor, receipts, photos ->
        photos.failSave = true
        editor.save()
        runCurrent()

        assertTrue(editor.uiState.value.photoSaveError)
        assertNull(editor.uiState.value.savedReceipt)

        photos.failSave = false
        editor.save()
        runCurrent()

        assertEquals(1, receipts.creations)
        assertEquals(photoUri, photos.photo)
        assertEquals(editor.uiState.value.createdReceipt, editor.uiState.value.savedReceipt)
    }

    @Test
    fun canFinishWithoutPhotoAfterCopyFails() = withEditor { editor, receipts, photos ->
        photos.failSave = true
        editor.save()
        runCurrent()
        editor.finishWithoutPhoto()

        assertEquals(1, receipts.creations)
        assertTrue(editor.uiState.value.savedReceipt != null)
        assertNull(photos.photo)
    }

    @Test
    fun restoredDraftCanBeSavedWithoutWaitingForOldPicker() {
        val savedState = SavedStateHandle(mapOf("receipt_photo_step" to "WaitingForPhoto"))
        val editor = createEditor(savedState)
        editor.onAction(AddReceiptAction.ShopNameChanged("Магазин"))
        editor.onAction(AddReceiptAction.CategoryChanged("Продукты"))
        editor.onAction(AddReceiptAction.AmountChanged("100"))

        assertEquals(ReceiptPhotoStep.Idle, editor.uiState.value.photoStep)
        assertTrue(editor.uiState.value.canSave)
    }

    @Test
    fun restoringDraftDoesNotRelaunchPermissionRequest() {
        val savedState = SavedStateHandle()
        val editor = createEditor(savedState)
        editor.onAction(AddReceiptAction.PickPhoto)
        assertEquals(ReceiptPhotoStep.CheckPermission, editor.uiState.value.photoStep)
        editor.onPermissionChecked(granted = false)
        assertEquals(ReceiptPhotoStep.RequestPermission, editor.uiState.value.photoStep)
        editor.onPhotoRequestLaunched()
        assertEquals(ReceiptPhotoStep.WaitingForPermission, editor.uiState.value.photoStep)

        val restored = createEditor(savedState)
        assertEquals(ReceiptPhotoStep.Idle, restored.uiState.value.photoStep)
        restored.onPermissionResult(granted = false)
        assertFalse(restored.uiState.value.photoPermissionDenied)
        assertEquals(ReceiptPhotoStep.Idle, restored.uiState.value.photoStep)

        restored.onAction(AddReceiptAction.PickPhoto)
        restored.onPermissionChecked(granted = false)
        restored.onPhotoRequestLaunched()
        restored.onPermissionResult(granted = false)
        assertTrue(restored.uiState.value.photoPermissionDenied)
        assertEquals(ReceiptPhotoStep.OpenPicker, restored.uiState.value.photoStep)
    }

    @Test
    fun restoredDraftKeepsExistingPhotoWhenReplacementIsCancelled() {
        val savedState = SavedStateHandle()
        withEditor(savedState) { editor, receipts, photos ->
            editor.onAction(AddReceiptAction.ShopNameChanged(" Магазин "))
            editor.onAction(AddReceiptAction.CategoryChanged(" Продукты "))
            editor.onAction(AddReceiptAction.AmountChanged(" 120 "))

            val restored = createEditor(savedState, receipts, photos)
            try {
                assertEquals(photoUri, restored.uiState.value.photoUri)
                restored.onAction(AddReceiptAction.PickPhoto)
                restored.onPhotoRequestLaunched()
                assertEquals(ReceiptPhotoStep.WaitingForPhoto, restored.uiState.value.photoStep)
                restored.onPhotoPicked(null)
                assertEquals(photoUri, restored.uiState.value.photoUri)

                restored.onAction(AddReceiptAction.RemovePhoto)
                assertNull(restored.uiState.value.photoUri)
                restored.save()
                runCurrent()

                val saved = checkNotNull(restored.uiState.value.savedReceipt)
                assertEquals("Магазин", saved.shopName)
                assertEquals("Продукты", saved.category)
                assertEquals(120L, saved.amountRub)
                assertNull(photos.photo)
            } finally {
                restored.viewModelScope.cancel()
            }
        }
    }

    @Test
    fun resetClearsDraftAndIgnoresLatePhotoResult() {
        val savedState = SavedStateHandle()
        val editor = createEditor(savedState)
        editor.onAction(AddReceiptAction.ShopNameChanged("Магазин"))
        editor.onAction(AddReceiptAction.PickPhoto)
        editor.onPermissionChecked(granted = true)
        editor.onPhotoRequestLaunched()
        assertEquals(ReceiptPhotoStep.WaitingForPhoto, editor.uiState.value.photoStep)

        editor.reset()
        editor.onPhotoPicked(photoUri)

        assertEquals(AddReceiptUiState(), editor.uiState.value)
        assertEquals(AddReceiptUiState(), createEditor(savedState).uiState.value)
        assertFalse(editor.uiState.value.canSave)
    }

    private fun createEditor(
        savedState: SavedStateHandle,
        receipts: TestReceipts = TestReceipts(),
        photos: FakeReceiptPhotoRepository = FakeReceiptPhotoRepository()
    ) = AddReceiptViewModel(savedState, receipts, photos, "Сумма", FakeHistoryConnection)

    private fun withEditor(
        savedState: SavedStateHandle = SavedStateHandle(),
        test: TestScope.(AddReceiptViewModel, TestReceipts, FakeReceiptPhotoRepository) -> Unit
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val receipts = TestReceipts()
        val photos = FakeReceiptPhotoRepository()
        val editor = createEditor(savedState, receipts, photos)
        try {
            editor.onAction(AddReceiptAction.ShopNameChanged("Магазин"))
            editor.onAction(AddReceiptAction.CategoryChanged("Продукты"))
            editor.onAction(AddReceiptAction.AmountChanged("100"))
            editor.onAction(AddReceiptAction.PickPhoto)
            editor.onPermissionChecked(false)
            editor.onPhotoRequestLaunched()
            editor.onPermissionResult(false)
            assertEquals(ReceiptPhotoStep.OpenPicker, editor.uiState.value.photoStep)
            editor.onPhotoRequestLaunched()
            editor.onPhotoPicked(photoUri)
            test(editor, receipts, photos)
        } finally {
            editor.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private class TestReceipts : FakeReceiptRepository() {
        var failCreation = false
        var creations = 0

        override suspend fun createReceipt(receipt: Receipt): Receipt {
            creations++
            if (failCreation) throw IOException()
            return receipt
        }
    }
}
