package com.example.jianji.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.jianji.JianjiApplication
import com.example.jianji.MainActivity
import com.example.jianji.data.CategoryType
import com.example.jianji.data.JianjiDatabase
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import com.example.jianji.ui.components.formatCurrencyCents
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeDailyExpenseTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun dailyExpenseTracksSelectedDateAndLiveTransactions() {
        val app = compose.activity.application as JianjiApplication
        val db = JianjiDatabase.getDatabase(app)
        val dao = db.transactionDao()
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val transactions = runBlocking {
            app.databaseReady.await()
            val category = db.categoryDao().getAllSnapshot().first { it.type == CategoryType.EXPENSE }
            val sample = listOf(
                Transaction(categoryId = category.id, amountCents = 1850, type = TransactionType.EXPENSE, date = today.atTime(8, 0)),
                Transaction(categoryId = category.id, amountCents = 1200, type = TransactionType.EXPENSE, date = today.atTime(9, 0)),
                Transaction(categoryId = category.id, amountCents = 10000, type = TransactionType.INCOME, date = today.atTime(10, 0)),
                Transaction(categoryId = category.id, amountCents = 30000, type = TransactionType.TRANSFER, date = today.atTime(11, 0)),
                Transaction(categoryId = category.id, amountCents = 1550, type = TransactionType.EXPENSE, date = yesterday.atTime(8, 0))
            )
            sample.zip(dao.insertAll(sample)) { transaction, id -> transaction.copy(id = id) }
        }
        try {
            assertExpense("今日支出", 3050)
            runBlocking { dao.softDeleteById(transactions.first().id, LocalDateTime.now()) }
            assertExpense("今日支出", 1200)
            runBlocking { dao.restoreTransaction(transactions.first().id) }
            assertExpense("今日支出", 3050)
            runBlocking { dao.update(transactions.first().copy(amountCents = 1950)) }
            assertExpense("今日支出", 3150)
            compose.onNodeWithText(today.format(DateTimeFormatter.ofPattern("M月d日"))).performClick()
            compose.onNodeWithText(yesterday.format(DateTimeFormatter.ofPattern("M/d"))).performClick()
            assertExpense("昨日支出", 1550)
        } finally {
            runBlocking { transactions.forEach { dao.delete(it) } }
        }
    }

    private fun assertExpense(label: String, cents: Long) {
        val text = "$label ${formatCurrencyCents(cents)}"
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).assertIsDisplayed()
    }
}
