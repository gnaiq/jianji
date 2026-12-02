package com.example.jianji.ui

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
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
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CalendarTotalsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun calendarCellShowsLiveExpenseTotalAndExcludesIncomeAndTransfers() {
        val app = compose.activity.application as JianjiApplication
        val db = JianjiDatabase.getDatabase(app)
        val dao = db.transactionDao()
        val day = LocalDate.now()
        val initial = runBlocking {
            app.databaseReady.await()
            val category = db.categoryDao().getAllSnapshot().first { it.type == CategoryType.EXPENSE }
            val sample = listOf(
                Transaction(categoryId = category.id, amountCents = 1850, type = TransactionType.EXPENSE, date = day.atTime(8, 0)),
                Transaction(categoryId = category.id, amountCents = 1200, type = TransactionType.EXPENSE, date = day.atTime(9, 0)),
                Transaction(categoryId = category.id, amountCents = 10000, type = TransactionType.INCOME, date = day.atTime(10, 0)),
                Transaction(categoryId = category.id, amountCents = 30000, type = TransactionType.TRANSFER, date = day.atTime(11, 0))
            )
            sample.zip(dao.insertAll(sample)) { row, id -> row.copy(id = id) }
        }
        val added = initial.first().copy(id = 0, amountCents = 500)
        var addedId: Long? = null
        try {
            compose.onNodeWithContentDescription("打开月历").performClick()
            assertCell(day, 3050)
            addedId = runBlocking { dao.insert(added) }
            assertCell(day, 3550)
            runBlocking { dao.softDeleteById(initial.first().id, LocalDateTime.now()) }
            assertCell(day, 1700)
            runBlocking { dao.restoreTransaction(initial.first().id) }
            assertCell(day, 3550)
        } finally {
            runBlocking {
                initial.forEach { dao.delete(it) }
                addedId?.let { dao.delete(added.copy(id = it)) }
            }
        }
    }

    private fun assertCell(day: LocalDate, cents: Long) {
        val description = "$day，支出 ${formatCurrencyCents(cents)}"
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(description).assertIsSelected()
    }
}
