package com.example.jianji.utils

import android.content.Context
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.jianji.data.JianjiDatabase
import com.example.jianji.data.SearchFilters
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import com.example.jianji.data.toHistoryQuery
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerUpgradeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation,
        JianjiDatabase::class.java.canonicalName,
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun upgradesOriginalV1LedgerThroughProductionMigrations() = runBlocking {
        val name = "ledger-upgrade-v1"
        context.deleteDatabase(name)
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("""
                CREATE TABLE categories (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, icon TEXT NOT NULL,
                    color TEXT NOT NULL, type TEXT NOT NULL, isDefault INTEGER NOT NULL
                )
            """)
            db.execSQL("""
                CREATE TABLE transactions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId INTEGER NOT NULL,
                    amount REAL NOT NULL, type TEXT NOT NULL, description TEXT NOT NULL, date TEXT NOT NULL,
                    createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL,
                    FOREIGN KEY(categoryId) REFERENCES categories(id) ON DELETE CASCADE
                )
            """)
            db.execSQL("INSERT INTO categories VALUES (1, '旧分类', '📁', '#6200EE', 'EXPENSE', 0)")
            db.execSQL("INSERT INTO transactions VALUES (101, 1, 12.34, 'EXPENSE', '旧记录', '$DATE', '$DATE', '$DATE')")
            db.version = 1
        }
        try {
            withLedger(name) { ledger ->
                val transaction = ledger.transactionDao().getTransactionsByDateRange(FROM, TO).first().single()
                assertEquals(101L, transaction.id)
                assertEquals(1234L, transaction.amountCents)
                assertEquals("旧记录", transaction.description)
                assertEquals("旧分类", ledger.categoryDao().getById(1)?.name)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun upgradesV7WithTagsAndV8WithDuplicateAndOrphanBudgets() = runBlocking {
        for (version in listOf(7, 8)) {
            val name = "ledger-upgrade-v$version"
            helper.createDatabase(name, 8).use { db ->
                if (version == 7) {
                    db.execSQL("DROP TABLE transactions")
                    db.execSQL("""
                        CREATE TABLE transactions (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId INTEGER NOT NULL,
                            amount_cents INTEGER NOT NULL, type TEXT NOT NULL, description TEXT NOT NULL,
                            date TEXT NOT NULL, accountId INTEGER, toAccountId INTEGER, deleted_at TEXT,
                            createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL,
                            FOREIGN KEY(categoryId) REFERENCES categories(id) ON DELETE CASCADE
                        )
                    """)
                    db.version = 7
                }
                insertLedger(db)
                db.execSQL("INSERT INTO budgets VALUES (30, 1, 12.34, 'MONTHLY', 2024, 2)")
                db.execSQL("INSERT INTO budgets VALUES (31, 1, 45.67, 'MONTHLY', 2024, 2)")
                db.execSQL("INSERT INTO budgets VALUES (32, 999, 8.20, 'MONTHLY', 2024, 3)")
            }
            try {
                withLedger(name) { ledger ->
                    assertPreservedLedger(ledger)
                    assertEquals(
                        mapOf(30L to 1234L, 31L to 4567L, 32L to 820L),
                        ledger.budgetDao().getAll().associate { it.id to it.amountCents }
                    )
                    assertEquals(4567L, ledger.budgetDao().getCategoryBudget(1, 2024, 2)?.amountCents)
                    assertNotNull(ledger.categoryDao().getById(999))
                }
            } finally {
                context.deleteDatabase(name)
            }
        }
    }

    @Test
    fun upgradesV9WithBothHistoricalBudgetColumnNames() = runBlocking {
        for (useOldColumn in listOf(false, true)) {
            val name = "ledger-upgrade-v9-$useOldColumn"
            helper.createDatabase(name, 9).use { db ->
                insertLedger(db)
                if (useOldColumn) {
                    db.execSQL("DROP TABLE budgets")
                    db.execSQL("""
                        CREATE TABLE budgets (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId INTEGER,
                            amount_cents INTEGER NOT NULL, period TEXT NOT NULL, year INTEGER NOT NULL, month INTEGER NOT NULL,
                            FOREIGN KEY(categoryId) REFERENCES categories(id)
                        )
                    """)
                }
                db.execSQL("INSERT INTO budgets VALUES (30, 1, 1234, 'MONTHLY', 2024, 2)")
            }
            try {
                withLedger(name) { ledger ->
                    assertPreservedLedger(ledger)
                    assertEquals(1234L, ledger.budgetDao().getAll().single().amountCents)
                }
            } finally {
                context.deleteDatabase(name)
            }
        }
    }

    @Test
    fun permanentDeletionOnlyRemovesConfirmedRowsStillInTheRecycleBin() = runBlocking {
        val name = "ledger-confirmed-purge"
        context.deleteDatabase(name)
        helper.createDatabase(name, 10).use { db -> insertLedger(db) }
        try {
            withLedger(name) { ledger ->
                val dao = ledger.transactionDao()
                val deleted = dao.getDeletedTransactions().first().single()
                val active = dao.getTransactionsByDateRange(FROM, TO).first().single()
                val preservedId = dao.insert(deleted.copy(id = 0))
                assertEquals(1, dao.purgeConfirmedDeleted(listOf(deleted.id, active.id, deleted.id)))
                assertEquals(setOf(active.id, preservedId), dao.getAllIncludingDeletedSnapshot().map { it.id }.toSet())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    private suspend fun withLedger(name: String, block: suspend (JianjiDatabase) -> Unit) {
        val database = Room.databaseBuilder(context, JianjiDatabase::class.java, name)
            .addMigrations(*JianjiDatabase.migrations)
            .build()
        try {
            block(database)
        } finally {
            database.close()
        }
    }

    private fun insertLedger(db: SupportSQLiteDatabase) {
        db.execSQL("INSERT INTO categories (id,name,icon,color,type,isDefault,isSystem,sortOrder,parentId) VALUES (1,'旧分类','📁','#6200EE','EXPENSE',0,0,0,0)")
        db.execSQL("INSERT INTO accounts (id,name,icon,isDefault) VALUES (10,'旧现金','💵',1),(11,'旧银行卡','💳',0)")
        db.execSQL("INSERT INTO tags (id,name,color,icon,sortOrder) VALUES (20,'旧标签','#6200EE','🏷️',0)")
        db.execSQL("INSERT INTO transactions (id,categoryId,amount_cents,type,description,date,accountId,toAccountId,deleted_at,createdAt,updatedAt) VALUES (101,1,1234,'TRANSFER','Café [*]','$DATE',10,11,NULL,'$DATE','$DATE'),(102,1,120,'EXPENSE','旧回收站','$DATE',10,NULL,'$DATE','$DATE','$DATE')")
        db.execSQL("INSERT INTO transaction_tags VALUES (101,20),(102,20)")
    }

    private suspend fun assertPreservedLedger(db: JianjiDatabase) {
        val dao = db.transactionDao()
        val transaction = dao.getTransactionsByDateRange(FROM, TO).first().single()
        assertEquals(101L, transaction.id)
        assertEquals(TransactionType.TRANSFER, transaction.type)
        assertEquals(10L, transaction.accountId)
        assertEquals(11L, transaction.toAccountId)
        assertEquals(1234L, transaction.amountCents)
        assertEquals(102L, dao.getDeletedTransactions().first().single().id)
        assertEquals(listOf(20L), db.tagDao().getTagIdsForTransaction(101L))
        assertEquals(listOf(20L), db.tagDao().getTagIdsForTransaction(102L))

        val source = dao.pageHistory(SearchFilters(text = "CAFÉ [*]", selectedTags = setOf(20L)).toHistoryQuery())
        val result = source.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 50, placeholdersEnabled = true))
        assertEquals(listOf(transaction), (result as PagingSource.LoadResult.Page<Int, Transaction>).data)
    }

    private companion object {
        const val DATE = "2024-02-03T12:00:00"
        val FROM: LocalDateTime = LocalDateTime.parse("2024-02-01T00:00:00")
        val TO: LocalDateTime = LocalDateTime.parse("2024-03-01T00:00:00")
    }
}
