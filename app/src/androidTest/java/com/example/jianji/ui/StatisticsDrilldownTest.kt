package com.example.jianji.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.jianji.JianjiApplication
import com.example.jianji.MainActivity
import com.example.jianji.data.CategoryType
import com.example.jianji.data.JianjiDatabase
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import com.example.jianji.ui.components.formatCurrencyCents
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StatisticsDrilldownTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun selectedDayOpensTheSameExpensesAndIsRestoredOnReturn() {
        val app = compose.activity.application as JianjiApplication
        val db = JianjiDatabase.getDatabase(app)
        val dao = db.transactionDao()
        val today = LocalDate.now()
        val entries = runBlocking {
            app.databaseReady.await()
            val category = db.categoryDao().getAllSnapshot().first { it.type == CategoryType.EXPENSE && !it.isSystem }
            val sample = listOf(
                Transaction(categoryId = category.id, amountCents = 1850, type = TransactionType.EXPENSE,
                    description = "测试午餐", date = today.atTime(8, 0)),
                Transaction(categoryId = category.id, amountCents = 1200, type = TransactionType.EXPENSE,
                    description = "测试地铁", date = today.atTime(9, 0)),
                Transaction(categoryId = category.id, amountCents = 10000, type = TransactionType.INCOME,
                    description = "测试收入", date = today.atTime(10, 0))
            )
            sample.zip(dao.insertAll(sample)) { row, id -> row.copy(id = id) }
        }
        try {
            compose.onNodeWithText("统计").performClick()
            val selectedPoint = "${today.format(DateTimeFormatter.ofPattern("M月d日"))} · 支出 ${formatCurrencyCents(3050)}"
            awaitText(selectedPoint)
            compose.onNodeWithText("最高 ${formatCurrencyCents(3050)}").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("查看流水").performScrollTo().performClick()
            val totals = "2 笔 · 支出 ${formatCurrencyCents(3050)} · 收入 ${formatCurrencyCents(0)}"
            awaitText(totals)
            compose.onNodeWithText(totals).assertIsDisplayed()
            compose.onNodeWithText("返回统计").performClick()
            awaitText(selectedPoint)
            compose.onNodeWithText("查看流水").assertIsDisplayed()
        } finally {
            runBlocking { entries.forEach { dao.delete(it) } }
        }
    }

    private fun awaitText(text: String) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
