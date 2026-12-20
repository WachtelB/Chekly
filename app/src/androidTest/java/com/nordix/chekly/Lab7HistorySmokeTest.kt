package com.nordix.chekly

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Lab7HistorySmokeTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun verifyHistoryScenarios() {
        rule.onNodeWithText("История").performClick()
        waitForText("Лимит на месяц")

        val search = rule.onNode(hasSetTextAction())
        search.performTextInput("п")
        search.performTextInput("ят")
        search.performTextInput("ёрочка")
        search.performImeAction()
        waitForText("Пятёрочка")
        rule.onNodeWithText("Яндекс Заправки").assertDoesNotExist()
        println("LAB7: rapid search passed")

        replaceQuery("")
        waitForText("Яндекс Заправки")
        repeat(2) { rule.onNodeWithContentDescription("Следующий месяц").performClick() }
        waitForText("За Декабрь 2026 пока нет чеков")
        rule.onNodeWithText("Добавить чек").assertExists()
        repeat(2) { rule.onNodeWithContentDescription("Предыдущий месяц").performClick() }
        waitForText("Лимит на месяц")
        replaceQuery("абракадабра")
        waitForText("По запросу «абракадабра» чеки не найдены")
        rule.onNodeWithText("Сбросить поиск и фильтры").performClick()
        waitForText("Яндекс Заправки")
        println("LAB7: empty period and empty search passed")

        replaceQuery("москва")
        waitForText("Пятёрочка")
        sort("Сначала новые", "Сначала дешевле")
        assertOrder("Вкусно и точка", "Пятёрочка")
        sort("Сначала дешевле", "Сначала дороже")
        assertOrder("Пятёрочка", "Вкусно и точка")
        rule.onAllNodesWithText("Продукты")[0].performClick()
        waitForText("Лимит для категории «Продукты»")
        rule.onNodeWithText("москва").assertIsDisplayed()
        rule.onNodeWithText("Пятёрочка").assertExists()
        rule.onNodeWithText("Вкусно и точка").assertDoesNotExist()
        println("LAB7: combined search, category and sort passed")

        replaceQuery("ошибка")
        waitForText("Ошибка фильтрации чеков. Проверьте запрос.")
        rule.onNodeWithText("Повторить").performClick()
        waitForText("Синхронизация истории чеков…")
        waitForText("Ошибка фильтрации чеков. Проверьте запрос.")
        println("LAB7: full error and retry passed")

        replaceQuery("limit_error")
        waitForText("Лимиты бюджета временно недоступны")
        rule.onNodeWithText("Обновить").performClick()
        waitForText("Синхронизация истории чеков…")
        waitForText("Лимиты бюджета временно недоступны")
        rule.onNodeWithText("Пятёрочка").performClick()
        waitForText("Детали чека")
        println("LAB7: partial error, retry and receipt navigation passed")
    }

    private fun replaceQuery(query: String) {
        val search = rule.onNode(hasSetTextAction())
        search.performTextReplacement(query)
        search.performImeAction()
    }

    private fun sort(current: String, next: String) {
        rule.onNodeWithText("Сортировка: $current").performClick()
        rule.onNodeWithText(next).performClick()
        waitForText("Сортировка: $next")
        waitForText("Лимит на месяц")
    }

    private fun assertOrder(first: String, second: String) {
        val firstTop = rule.onNodeWithText(first).fetchSemanticsNode().boundsInRoot.top
        val secondTop = rule.onNodeWithText(second).fetchSemanticsNode().boundsInRoot.top
        assertTrue(firstTop < secondTop)
    }

    private fun waitForText(text: String) {
        rule.waitUntil(timeoutMillis = 12_000) {
            rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
