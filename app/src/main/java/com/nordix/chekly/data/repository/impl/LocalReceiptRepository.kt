package com.nordix.chekly.data.repository.impl

import android.content.Context
import com.nordix.chekly.data.local.prefs.PrefsReceiptStorage
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.search.ReceiptPage
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.search.normalizeForSearch
import com.nordix.chekly.data.model.sampleReceipts
import com.nordix.chekly.data.repository.ReceiptRepository
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val demoSearchDelay = 350.milliseconds
private val demoSearchErrors = setOf("error", "ошибка")

internal class LocalReceiptRepository(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ReceiptRepository {
    private val saveLock = Mutex()
    private val storage = PrefsReceiptStorage(context, ioDispatcher)
    private val receipts = MutableStateFlow<List<Receipt>?>(null)

    override fun observeForPeriod(period: SelectedPeriod) = flow {
        readReceipts()
        emitAll(receipts.filterNotNull().map { list ->
            list.filter { it.monthIndex == period.monthIndex && it.year == period.year }
        }.distinctUntilChanged())
    }

    override fun observeReceipt(id: String) = flow {
        readReceipts()
        emitAll(receipts.filterNotNull().map { list -> list.find { it.id == id } }.distinctUntilChanged())
    }

    override suspend fun refreshPage(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String?
    ): ReceiptPage = withContext(defaultDispatcher) {
        delay(demoSearchDelay)
        if (query.normalizeForSearch() in demoSearchErrors) throw IOException()

        var hasAnyInPeriod = false
        var totalSpentRub = 0L
        for (receipt in readReceipts()) {
            ensureActive()
            if (receipt.monthIndex != period.monthIndex || receipt.year != period.year) continue
            hasAnyInPeriod = true
            if (category != null && !ReceiptCategory.matches(receipt.category, category)) continue
            totalSpentRub += receipt.amountRub
        }
        ReceiptPage(hasAnyInPeriod, totalSpentRub, nextCursor = null)
    }

    override suspend fun refreshPeriod(period: SelectedPeriod) {
        readReceipts()
    }

    override suspend fun refreshReceipt(id: String) {
        loadReceipt(id)
    }

    override suspend fun loadReceipt(id: String): Receipt =
        readReceipts().find { it.id == id } ?: throw ReceiptRequestException(ReceiptRequestError.NotFound)

    override suspend fun saveReceipt(receipt: Receipt): Receipt = withContext(ioDispatcher) {
        saveLock.withLock {
            val snapshot = loadIfNeeded()
            val current = snapshot.find { it.id == receipt.id }
                ?: throw ReceiptRequestException(ReceiptRequestError.NotFound)
            if (current.version != receipt.version) throw ReceiptRequestException(ReceiptRequestError.Conflict)
            val saved = receipt.copy(version = receipt.version + 1)
            persist(snapshot.map { if (it.id == receipt.id) saved else it })
            saved
        }
    }

    override suspend fun createReceipt(receipt: Receipt): Receipt = withContext(ioDispatcher) {
        saveLock.withLock {
            val snapshot = loadIfNeeded()
            val current = snapshot.find { it.id == receipt.id }
            if (current != null) {
                if (current != receipt) throw ReceiptRequestException(ReceiptRequestError.Conflict)
                current
            } else {
                persist(snapshot + receipt)
                receipt
            }
        }
    }

    override suspend fun deleteReceipt(id: String) {
        withContext(ioDispatcher) {
            saveLock.withLock {
                val snapshot = loadIfNeeded()
                if (snapshot.any { it.id == id }) persist(snapshot.filterNot { it.id == id })
            }
        }
    }

    private suspend fun readReceipts(): List<Receipt> =
        receipts.value ?: saveLock.withLock { loadIfNeeded() }

    private suspend fun loadIfNeeded(): List<Receipt> =
        receipts.value ?: (storage.load() ?: sampleReceipts).also { receipts.value = it }

    private suspend fun persist(updated: List<Receipt>) {
        storage.save(updated)
        receipts.value = updated
    }
}
