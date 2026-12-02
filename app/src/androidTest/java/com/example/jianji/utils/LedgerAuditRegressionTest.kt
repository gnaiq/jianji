package com.example.jianji.utils

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.jianji.core.io.ExcelExportManager
import com.example.jianji.data.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.junit.Test

@RunWith(AndroidJUnit4::class)
class LedgerAuditRegressionTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, JianjiDatabase::class.java).build()
    private val time = LocalDateTime.of(2026, 3, 2, 10, 0)

    @After
    fun close() = db.close()

    @Test
    fun accountDeletionKeepsBothSidesAndAllowsRemovingUnusedAccount() = runBlocking {
        val accounts = db.accountDao()
        val categoryId = db.categoryDao().insert(Category(name = "分类", type = CategoryType.EXPENSE))
        val source = accounts.insert(Account(name = "现金", isDefault = true))
        val target = accounts.insert(Account(name = "银行卡"))
        val unused = accounts.insert(Account(name = "备用"))
        val transfer = db.transactionDao().insert(Transaction(
            categoryId = categoryId, accountId = source, toAccountId = target, amountCents = 10_000,
            type = TransactionType.TRANSFER, date = time, deletedAt = time
        ))
        assertTrue(runCatching { accounts.deleteUnused(target) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(target, db.transactionDao().getById(transfer)?.toAccountId)
        accounts.deleteUnused(unused)
        assertEquals(listOf(source, target), accounts.getAll().map { it.id })
    }

    @Test
    fun dependentChildPreventsPartialParentDeletion() = runBlocking {
        val categories = db.categoryDao()
        val parent = categories.insert(Category(name = "生活", type = CategoryType.EXPENSE))
        val child = categories.insert(Category(name = "餐饮", type = CategoryType.EXPENSE, parentId = parent))
        val txId = db.transactionDao().insert(Transaction(
            categoryId = child, amountCents = 50, type = TransactionType.EXPENSE, date = time
        ))
        val budget = Budget(categoryId = child, year = 2026, month = 3, amountCents = 500, period = BudgetPeriod.MONTHLY)
        val budgetId = db.budgetDao().insert(budget)
        assertTrue(runCatching { categories.deleteSafely(parent, true) }.exceptionOrNull() is IllegalArgumentException)
        db.budgetDao().delete(budget.copy(id = budgetId))
        db.recurringTransactionDao().insert(RecurringTransaction(
            categoryId = child, amountCents = 50, type = TransactionType.EXPENSE,
            frequency = RecurringFrequency.MONTHLY, nextRunDate = time
        ))
        assertTrue(runCatching { categories.deleteSafely(parent, true) }.exceptionOrNull() is IllegalArgumentException)
        assertNotNull(categories.getById(parent))
        assertEquals(parent, categories.getById(child)?.parentId)
        assertEquals(child, db.transactionDao().getById(txId)?.categoryId)
    }

    @Test
    fun historyTotalsRequireEverySelectedTag() = runBlocking {
        val categoryId = db.categoryDao().insert(Category(name = "餐饮", type = CategoryType.EXPENSE))
        val rows = db.transactionDao().insertAll(listOf(100L, 200L).map {
            Transaction(categoryId = categoryId, amountCents = it, type = TransactionType.EXPENSE, date = time)
        })
        val ids = listOf(10L, 11L)
        db.tagDao().insertAll(listOf(Tag(id = ids[0], name = "报销"), Tag(id = ids[1], name = "差旅")))
        db.tagDao().insertCrossRefs(listOf(
            TransactionTagCrossRef(rows[0], ids[0]), TransactionTagCrossRef(rows[1], ids[0]), TransactionTagCrossRef(rows[1], ids[1])
        ))
        val actual = TransactionRepository(db.transactionDao()).observeHistoryTotals(SearchFilters(selectedTags = ids.toSet())).first()
        assertEquals(HistoryTotals(1, 200, 0), actual)
    }

    @Test
    fun annualBudgetUsesWholeYearUpToTodayAndKeepsCategoryScope() = runBlocking {
        val categoryId = db.categoryDao().insert(Category(name = "餐饮", type = CategoryType.EXPENSE))
        db.transactionDao().insertAll(listOf(time.minusMonths(2).plusDays(5), time, time.plusDays(1)).map {
            Transaction(categoryId = categoryId, amountCents = 100, type = TransactionType.EXPENSE, date = it)
        })
        val repo = TransactionRepository(db.transactionDao())
        val budget = Budget(categoryId = categoryId, year = 2026, amountCents = 1000, period = BudgetPeriod.YEARLY)
        val spent = repo.getBudgetProgress(budget, LocalDate.of(2026, 3, 2))
        assertEquals(2.0, spent.spent, 0.0)
        assertEquals(1.0, repo.getBudgetProgress(budget.copy(period = BudgetPeriod.MONTHLY, month = 3), time.toLocalDate()).spent, 0.0)
    }

    @Test
    fun exportedWorkbookKeepsTransferTypeAndBothAccounts() = runBlocking {
        val result = ExcelExportManager(context).exportToExcel(
            listOf(Transaction(
                categoryId = 1, accountId = 1, toAccountId = 2, amountCents = 10_000,
                type = TransactionType.TRANSFER, date = time
            )),
            listOf(Category(id = 1, name = "转账", type = CategoryType.EXPENSE)),
            listOf(Account(id = 1, name = "现金"), Account(id = 2, name = "银行卡"))
        )
        try {
            ZipFile(result.file).use { workbook ->
                val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                fun nodes(path: String, name: String) = workbook.getInputStream(workbook.getEntry(path)).use {
                    builder.parse(it).getElementsByTagName(name)
                }
                val strings = nodes("xl/sharedStrings.xml", "t")
                val cells = nodes("xl/worksheets/sheet1.xml", "c")
                fun value(address: String): String {
                    val cell = (0 until cells.length).map(cells::item)
                        .first { it.attributes.getNamedItem("r").nodeValue == address }
                    return strings.item(cell.textContent.toInt()).textContent
                }
                assertEquals("转账", value("C2"))
                assertEquals("现金", value("G2"))
                assertEquals("银行卡", value("H2"))
            }
        } finally {
            result.file.delete()
        }
    }
}
