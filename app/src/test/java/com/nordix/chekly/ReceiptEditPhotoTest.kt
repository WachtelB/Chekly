package com.nordix.chekly

import androidx.lifecycle.SavedStateHandle
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.history.ReceiptEditViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptEditPhotoTest {
    @Test
    fun removingSavedPhotoSurvivesDraftRestorationAndCanBeDiscarded() {
        val original = checkNotNull(ReceiptRepository.getReceiptById("1"))
        val oldPhoto = "content://receipt/old"
        val newPhoto = "content://receipt/new"

        fun setStoredPhoto(photoUri: String?) = ReceiptRepository.updateReceipt(
            id = original.id,
            shopName = original.shopName,
            shopAddress = original.shopAddress,
            category = original.category,
            dateText = original.dateText,
            items = original.items,
            photoUri = photoUri
        )

        try {
            assertTrue(setStoredPhoto(oldPhoto))
            val handle = SavedStateHandle()
            val editor = ReceiptEditViewModel(handle).apply { init(original.id) }
            editor.onPhotoChange(original.id, newPhoto)
            assertEquals(newPhoto, ReceiptEditViewModel(handle).apply { init(original.id) }.uiState.value.photoUri)

            editor.onPhotoChange(original.id, null)
            val restored = ReceiptEditViewModel(handle).apply { init(original.id) }
            assertNull(restored.uiState.value.photoUri)
            assertTrue(restored.uiState.value.hasUnsavedChanges)
            assertEquals(oldPhoto, ReceiptRepository.getReceiptById(original.id)?.photoUri)

            restored.discardDraft(original.id)
            restored.init(original.id)
            assertEquals(oldPhoto, restored.uiState.value.photoUri)
        } finally {
            setStoredPhoto(original.photoUri)
        }
    }
}
