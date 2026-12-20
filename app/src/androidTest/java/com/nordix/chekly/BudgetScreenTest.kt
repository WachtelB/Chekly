package com.nordix.chekly

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.text.NumberFormat

@RunWith(AndroidJUnit4::class)
class BudgetScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun monthlyLimitCanBeEditedRemovedAndAddedInBudgetAndUpdatesHistory() {
        val editGroceries = "Изменить лимит для категории «Продукты»"
        val monthlyLimit = "Лимит на месяц"
        val newLimitRub = 18_765L
        val amountFormat = NumberFormat.getIntegerInstance()

        rule.onNodeWithText("Бюджет").performClick()
        waitForText("Лимиты по категориям")
        rule.onNodeWithContentDescription("Следующий месяц").performClick()
        waitForText("Ноябрь 2026")
        rule.onNodeWithContentDescription("Предыдущий месяц").performClick()
        waitForText("Октябрь 2026")
        rule.onNodeWithText("Октябрь 2026").performClick()
        waitForText("Выберите месяц и год")
        rule.onNodeWithText("Применить").performClick()
        waitForText("Выберите месяц и год", exists = false)
        rule.onNodeWithContentDescription(editGroceries).performClick()
        val amount = rule.onNode(hasSetTextAction())
        amount.performTextReplacement("0")
        rule.onNodeWithText("Сохранить").performClick()
        val upperBound = amountFormat.format(1_000_000_000L)
        rule.onNodeWithText("Введите сумму от 1 до $upperBound ₽").assertIsDisplayed()
        amount.performTextReplacement(newLimitRub.toString())
        rule.onNodeWithText("Сохранить").performClick()
        waitForText(monthlyLimit, exists = false)

        rule.onNodeWithText("История").performClick()
        selectGroceriesInHistory()
        waitForText("из ${amountFormat.format(newLimitRub)} ₽", substring = true)

        rule.activityRule.scenario.recreate()
        selectGroceriesInHistory()
        waitForText("из ${amountFormat.format(newLimitRub)} ₽", substring = true)

        rule.onNodeWithText("Бюджет").performClick()
        rule.onNodeWithText("Год").performClick()
        waitForText("из ${amountFormat.format(327_765L)} ₽", substring = true)
        rule.onNodeWithText("Неделя").performClick()
        waitForText("19–25")
        waitForText("из ${amountFormat.format(6_948L)} ₽", substring = true)
        rule.onNodeWithText("Месяц").performClick()
        rule.onNodeWithContentDescription(editGroceries).performClick()
        rule.onNodeWithText("Убрать лимит").performClick()
        waitForText(monthlyLimit, exists = false)

        rule.onNodeWithText("История").performClick()
        selectGroceriesInHistory()
        waitForText("Для этой категории лимит не установлен")

        rule.onNodeWithText("Бюджет").performClick()
        rule.onNodeWithText("Лимит").performClick()
        rule.onNodeWithText("Категория: Продукты").assertIsDisplayed()
        amount.performTextReplacement("15000")
        rule.onNodeWithText("Сохранить").performClick()
        waitForText(monthlyLimit, exists = false)
        rule.onNodeWithContentDescription(editGroceries).assertIsDisplayed()
    }

    private fun selectGroceriesInHistory() {
        val month = "Лимит на месяц"
        val groceries = "Лимит для категории «Продукты»"
        rule.waitUntil(timeoutMillis = 15_000) {
            rule.onAllNodesWithText(month).fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodesWithText(groceries).fetchSemanticsNodes().isNotEmpty()
        }
        if (rule.onAllNodesWithText(month).fetchSemanticsNodes().isNotEmpty()) {
            rule.onAllNodesWithText("Продукты")[0].performClick()
        }
        waitForText(groceries)
    }

    private fun waitForText(text: String, substring: Boolean = false, exists: Boolean = true) {
        rule.waitUntil(timeoutMillis = 15_000) {
            rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() == exists
        }
    }
}
