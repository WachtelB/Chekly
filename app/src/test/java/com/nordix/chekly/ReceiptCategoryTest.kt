package com.nordix.chekly

import com.nordix.chekly.budget.BudgetRange
import com.nordix.chekly.budget.budgetOverview
import com.nordix.chekly.data.model.MONTHS_PER_YEAR
import com.nordix.chekly.data.model.budget.MonthlyBudgetLimits
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.sampleReceipts
import com.nordix.chekly.main.calculateCategoryExpenses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptCategoryTest {
    @Test
    fun budgetAndHistoryGroupUnknownCategoryWithOther() {
        val original = sampleReceipts.first()
        val namedOther = original.copy(id = "2", category = ReceiptCategory.OTHER.storedName)
        val unknown = original.copy(id = "3", category = "Книги")
        val known = original.copy(category = " ПРОДУКТЫ ")
        val receipts = listOf(known, namedOther, unknown)
        val limits = List(MONTHS_PER_YEAR) { MonthlyBudgetLimits(0, emptyMap()) }
        val period = SelectedPeriod(original.monthIndex, original.year)
        val otherAmount = namedOther.amountRub + unknown.amountRub

        BudgetRange.entries.forEach { range ->
            val budget = budgetOverview(period, range, receipts, limits, selectedWeek = null)
            assertEquals(otherAmount, budget.spentByCategory[ReceiptCategory.OTHER])
            assertEquals(known.amountRub, budget.spentByCategory[ReceiptCategory.GROCERIES])
        }
        val overview = calculateCategoryExpenses(receipts)
        assertEquals(otherAmount, overview.single { it.name == ReceiptCategory.OTHER.storedName }.amountRub)
        assertTrue(ReceiptCategory.matches(unknown.category, ReceiptCategory.OTHER.storedName))
        assertFalse(ReceiptCategory.matches(known.category, ReceiptCategory.OTHER.storedName))
        assertEquals("Книги", unknown.category)
    }
}
