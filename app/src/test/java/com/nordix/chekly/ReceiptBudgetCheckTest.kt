package com.nordix.chekly

import com.nordix.chekly.data.model.budget.MonthlyBudgetLimits
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.sync.ReceiptBudgetCheck
import com.nordix.chekly.data.model.ReceiptItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiptBudgetCheckTest {
    @Test
    fun sumsReceiptItemsAndReportsTheExcess() {
        val result = ReceiptBudgetCheck.calculate(
            listOf(receipt("first", quantity = 2, priceRub = 300), receipt("second", quantity = 1, priceRub = 500)),
            MonthlyBudgetLimits(1000, emptyMap())
        )

        assertEquals(1100L, result.spentRub)
        assertEquals(100L, result.excessRub)
    }

    @Test
    fun reachingTheLimitDoesNotCountAsOverspending() {
        val result = ReceiptBudgetCheck.calculate(
            listOf(receipt("first", quantity = 2, priceRub = 500)),
            MonthlyBudgetLimits(1000, emptyMap())
        )

        assertEquals(0L, result.excessRub)
    }

    @Test
    fun zeroLimitIsTreatedAsBudgetNotConfigured() {
        val result = ReceiptBudgetCheck.calculate(
            listOf(receipt("first", quantity = 1, priceRub = 500)),
            MonthlyBudgetLimits(0, emptyMap())
        )

        assertNull(result.limitRub)
        assertEquals(500L, result.spentRub)
        assertEquals(0L, result.excessRub)
    }

    private fun receipt(id: String, quantity: Int, priceRub: Long) =
        Receipt(id, "Магазин", "", "Продукты", "", items = listOf(ReceiptItem(id, "Товар", quantity, priceRub)))
}
