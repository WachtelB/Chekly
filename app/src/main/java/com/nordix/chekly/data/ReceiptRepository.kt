package com.nordix.chekly.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.text.ParsePosition
import kotlin.time.Duration.Companion.milliseconds

object ReceiptRepository : ReceiptDataSource {
    private val saveLock = Mutex()
    private var localStore: LocalReceiptStore? = null

    internal fun initialize(store: LocalReceiptStore) {
        localStore = store
        val saved = store.load()
        if (saved.isNotEmpty()) _receipts.value = saved
    }

    private val _receipts = MutableStateFlow(sampleReceipts)
    val receipts: StateFlow<List<Receipt>> = _receipts.asStateFlow()

    private val _selectedPeriod = MutableStateFlow(SelectedPeriod())
    val selectedPeriod: StateFlow<SelectedPeriod> = _selectedPeriod.asStateFlow()

    fun setPeriod(monthIndex: Int, year: Int) {
        _selectedPeriod.value = SelectedPeriod(monthIndex = monthIndex, year = year)
    }

    fun getReceiptById(id: String): Receipt? {
        return _receipts.value.find { it.id == id }
    }

    override suspend fun searchReceipts(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String?
    ): ReceiptSearchResponse = withContext(Dispatchers.Default) {
        delay(350.milliseconds)

        val normalizedQuery = query.normalizeForSearch()
        if (normalizedQuery == "error" || normalizedQuery == "ошибка") {
            throw IOException("Ошибка фильтрации чеков. Проверьте запрос.")
        }
        var hasAnyInPeriod = false
        var totalSpentRub = 0L
        val matchingReceipts = mutableListOf<Receipt>()
        for (receipt in receipts.value) {
            ensureActive()
            if (receipt.monthIndex != period.monthIndex || receipt.year != period.year) continue
            hasAnyInPeriod = true
            if (category != null && !ReceiptCategory.matches(receipt.category, category)) continue
            totalSpentRub += receipt.amountRub

            val matchesQuery = normalizedQuery.isEmpty() ||
                    receipt.shopName.normalizeForSearch().contains(normalizedQuery) ||
                    receipt.category.normalizeForSearch().contains(normalizedQuery) ||
                    receipt.shopAddress.normalizeForSearch().contains(normalizedQuery) ||
                    receipt.items.any { item ->
                        ensureActive()
                        item.name.normalizeForSearch().contains(normalizedQuery)
                    }
            if (matchesQuery) matchingReceipts.add(receipt)
        }

        val sorted = when (sortOrder) {
            ReceiptSortOrder.BY_DATE_DESC -> {
                val dateFormat = receiptDateFormat()
                matchingReceipts.sortedByDescending { receipt ->
                    dateFormat.parse(receipt.dateText, ParsePosition(0))?.time ?: Long.MIN_VALUE
                }
            }
            ReceiptSortOrder.BY_AMOUNT_DESC -> matchingReceipts.sortedByDescending { it.amountRub }
            ReceiptSortOrder.BY_AMOUNT_ASC -> matchingReceipts.sortedBy { it.amountRub }
        }
        ReceiptSearchResponse(sorted, hasAnyInPeriod, totalSpentRub)
    }

    override suspend fun loadReceipt(id: String): Receipt =
        getReceiptById(id) ?: throw ReceiptRequestException(ReceiptRequestError.NotFound)

    override suspend fun saveReceipt(receipt: Receipt): Receipt = withContext(Dispatchers.IO) {
        saveLock.withLock {
            val current = loadReceipt(receipt.id)
            if (current.version != receipt.version) throw ReceiptRequestException(ReceiptRequestError.Conflict)
            val saved = receipt.copy(version = receipt.version + 1)
            persist(receipts.value.map { if (it.id == saved.id) saved else it })
            saved
        }
    }

    override suspend fun createReceipt(receipt: Receipt): Receipt = withContext(Dispatchers.IO) {
        saveLock.withLock {
            val current = getReceiptById(receipt.id)
            if (current != null) {
                if (current != receipt) throw ReceiptRequestException(ReceiptRequestError.Conflict)
                current
            } else {
                persist(receipts.value + receipt)
                receipt
            }
        }
    }

    private fun persist(updated: List<Receipt>) {
        localStore?.save(updated)
        _receipts.value = updated
    }

    internal fun publishSavedReceipt(receipt: Receipt) {
        _receipts.update { list ->
            if (list.none { it.id == receipt.id }) {
                list + receipt
            } else {
                list.map { if (it.id == receipt.id && it.version < receipt.version) receipt else it }
            }
        }
    }
}
