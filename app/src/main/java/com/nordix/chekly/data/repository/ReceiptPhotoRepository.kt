package com.nordix.chekly.data.repository

import kotlinx.coroutines.flow.StateFlow

interface ReceiptPhotoRepository {
    val updates: StateFlow<Long>

    suspend fun find(id: String): String?

    suspend fun save(id: String, uri: String?)
}
