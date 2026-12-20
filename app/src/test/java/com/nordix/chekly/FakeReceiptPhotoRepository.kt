package com.nordix.chekly

import com.nordix.chekly.data.repository.ReceiptPhotoRepository
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeReceiptPhotoRepository(var photo: String? = null) : ReceiptPhotoRepository {
    override val updates = MutableStateFlow(0L)
    var failSave = false

    override suspend fun find(id: String): String? = photo

    override suspend fun save(id: String, uri: String?) {
        if (failSave) throw IOException()
        photo = uri
        updates.value++
    }
}
