package com.nordix.chekly.data

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.IOException
import java.text.ParsePosition
import java.text.SimpleDateFormat
import kotlin.time.Duration.Companion.milliseconds

@Immutable
@Serializable
data class SelectedPeriod(
    val monthIndex: Int = 9,
    val year: Int = 2026
)

@Immutable
@Serializable
data class ReceiptItem(
    val id: String,
    val name: String,
    val quantity: Int,
    val priceRub: Long
) {
    val totalRub: Long get() = quantity * priceRub
}

@Immutable
@Serializable
data class Receipt(
    val id: String,
    val shopName: String,
    val shopAddress: String,
    val category: String,
    val dateText: String,
    val monthIndex: Int = 9,
    val year: Int = 2026,
    val items: List<ReceiptItem> = emptyList(),
    val version: Long = 1L
) {
    val amountRub: Long
        get() = items.sumOf { it.totalRub }
}

object ReceiptRepository : ReceiptDataSource {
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
        if (period.monthIndex == 7 && period.year == 2026) {
            throw IOException("Не удалось загрузить историю за август 2026.")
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
                val dateFormat = SimpleDateFormat("d MMM yyyy, HH:mm", russianLocale)
                dateFormat.isLenient = false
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

    override suspend fun saveReceipt(receipt: Receipt): Receipt {
        val saved = receipt.copy(version = receipt.version + 1)
        _receipts.update { list ->
            val current = list.find { it.id == receipt.id }
                ?: throw ReceiptRequestException(ReceiptRequestError.NotFound)
            if (current.version != receipt.version) {
                throw ReceiptRequestException(ReceiptRequestError.Conflict)
            }
            list.map { if (it.id == saved.id) saved else it }
        }
        return saved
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

val sampleReceipts = listOf(
    Receipt(
        id = "1",
        shopName = "Пятёрочка",
        shopAddress = "Москва, Каширское ш., 31",
        category = "Продукты",
        dateText = "25 окт. 2026, 18:40",
        monthIndex = 9,
        year = 2026,
        items = listOf(
            ReceiptItem("1_1", "Молоко домик в деревне 3.2%", 2, 95),
            ReceiptItem("1_2", "Филе куриное охлажденное", 1, 420),
            ReceiptItem("1_3", "Сыр Российский 200г", 1, 240),
            ReceiptItem("1_4", "Кофе зерновой 1кг", 1, 1370)
        )
    ),
    Receipt(
        id = "2",
        shopName = "Яндекс Заправки",
        shopAddress = "Москва, Варшавское ш., 141",
        category = "Транспорт",
        dateText = "24 окт. 2026, 09:15",
        monthIndex = 9,
        year = 2026,
        items = listOf(
            ReceiptItem("2_1", "АИ-95 (35 л)", 35, 60)
        )
    ),
    Receipt(
        id = "3",
        shopName = "Вкусно и точка",
        shopAddress = "Москва, м. Каширская",
        category = "Кафе",
        dateText = "24 окт. 2026, 13:20",
        monthIndex = 9,
        year = 2026,
        items = listOf(
            ReceiptItem("3_1", "Биг Спешиал Комбо", 1, 465),
            ReceiptItem("3_2", "Наггетсы 9 шт.", 1, 165),
            ReceiptItem("3_3", "Капучино большой", 1, 170)
        )
    ),
    Receipt(
        id = "4",
        shopName = "Киномакс",
        shopAddress = "ТРЦ Москворечье",
        category = "Развлечения",
        dateText = "22 окт. 2026, 20:00",
        monthIndex = 9,
        year = 2026,
        items = listOf(
            ReceiptItem("4_1", "Билет в кино VIP", 2, 650),
            ReceiptItem("4_2", "Попкорн карамельный большой", 1, 500)
        )
    ),
    Receipt(
        id = "5",
        shopName = "Перекрёсток",
        shopAddress = "Москва, пр-т Андропова, 22",
        category = "Продукты",
        dateText = "15 нояб. 2026, 19:10",
        monthIndex = 10,
        year = 2026,
        items = listOf(
            ReceiptItem("5_1", "Форель слабосолёная 200г", 1, 590),
            ReceiptItem("5_2", "Авокадо Хасс", 2, 180)
        )
    )
)
