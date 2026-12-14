package com.nordix.chekly.data.repository.impl

import android.content.Context
import android.net.Uri
import com.nordix.chekly.data.repository.ReceiptPhotoRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

private const val PHOTO_DIRECTORY = "receipt-photos"
private const val MAX_PHOTO_BYTES = 20L * 1024 * 1024

internal class FileReceiptPhotoRepository(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ReceiptPhotoRepository {
    private val appContext = context.applicationContext
    private val directory by lazy { File(appContext.noBackupFilesDir, PHOTO_DIRECTORY) }

    private val revision = MutableStateFlow(0L)
    override val updates = revision.asStateFlow()

    override suspend fun find(id: String): String? = withContext(ioDispatcher) {
        photoFile(id).takeIf { it.isFile }?.let { Uri.fromFile(it).toString() }
    }

    override suspend fun save(id: String, uri: String?) = withContext(ioDispatcher) {
        val target = photoFile(id)
        if (uri == null) {
            if (target.exists()) {
                if (!target.delete()) throw IOException()
                revision.update { it + 1 }
            }
            return@withContext
        }
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException()
        val temporary = File.createTempFile("photo-", ".tmp", directory)
        try {
            val input = appContext.contentResolver.openInputStream(Uri.parse(uri)) ?: throw IOException()
            input.use { source ->
                temporary.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var size = 0L
                    while (true) {
                        ensureActive()
                        val count = source.read(buffer)
                        if (count < 0) break
                        size += count
                        if (size > MAX_PHOTO_BYTES) throw IOException()
                        output.write(buffer, 0, count)
                    }
                    if (size == 0L) throw IOException()
                }
            }
            if (!temporary.renameTo(target)) throw IOException()
        } finally {
            temporary.delete()
        }
        revision.update { it + 1 }
    }

    private fun photoFile(id: String): File =
        File(directory, "receipt_${Uri.encode(id)}.image")
}
