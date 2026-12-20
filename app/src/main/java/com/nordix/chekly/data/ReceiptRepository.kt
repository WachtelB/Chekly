package com.nordix.chekly.data

import android.content.Context
import com.nordix.chekly.addreceipt.ReceiptStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.text.ParsePosition
import kotlin.time.Duration.Companion.milliseconds

private val demoReceiptSearchDelay = 350.milliseconds
private val demoFilterErrorQueries = setOf("error", "ошибка")

object ReceiptRepository : ReceiptsDataSource {
    private var receiptStore: ReceiptStore? = null

    private val _receipts = MutableStateFlow(sampleReceipts)
    val receipts: StateFlow<List<Receipt>> = _receipts.asStateFlow()

    private val _selectedPeriod = MutableStateFlow(SelectedPeriod())
    val selectedPeriod: StateFlow<SelectedPeriod> = _selectedPeriod.asStateFlow()

    internal fun loadSavedReceipts(context: Context) {
        if (receiptStore != null) return
        val store = ReceiptStore(context.applicationContext)
        val saved = store.load()
        receiptStore = store
        val byId = saved.associateBy { it.id }
        _receipts.update { current ->
            val currentIds = current.map { it.id }.toSet()
            saved.filterNot { it.id in currentIds } + current.map { byId[it.id] ?: it }
        }
    }

    internal fun addReceipt(receipt: Receipt): Boolean {
        if (!checkNotNull(receiptStore).save(receipt)) return false
        _receipts.update { listOf(receipt) + it }
        return true
    }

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
        sortOrder: ReceiptSortOrder
    ): ReceiptSearchResponse = withContext(Dispatchers.Default) {
        delay(demoReceiptSearchDelay)

        val normalizedQuery = query.normalizeForSearch()
        if (normalizedQuery in demoFilterErrorQueries) {
            throw ReceiptSearchException(ReceiptSearchException.Reason.FILTER)
        }
        if (period == SelectedPeriod.demoFailure) {
            throw ReceiptSearchException(ReceiptSearchException.Reason.PERIOD)
        }

        var hasAnyInPeriod = false
        var totalSpentRub = 0L
        val matchingReceipts = mutableListOf<Receipt>()
        for (receipt in receipts.value) {
            ensureActive()
            if (receipt.monthIndex != period.monthIndex || receipt.year != period.year) continue
            hasAnyInPeriod = true
            if (category != null && receipt.category != category) continue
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

    fun updateReceipt(
        id: String,
        shopName: String,
        shopAddress: String,
        category: String,
        dateText: String,
        items: List<ReceiptItem>,
        photoUri: String?
    ): Boolean {
        val receipt = getReceiptById(id) ?: return false
        val updated = receipt.copy(
            shopName = shopName.trim(),
            shopAddress = shopAddress.trim(),
            category = category.trim(),
            dateText = dateText.trim(),
            items = items,
            photoUri = photoUri
        )
        if (receiptStore?.save(updated, previousPhotoUri = receipt.photoUri) == false) return false
        _receipts.update { list -> list.map { if (it.id == id) updated else it } }
        return true
    }
}
