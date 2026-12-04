package com.example.jianji.ui

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.jianji.data.*
import com.example.jianji.ui.viewmodel.TransactionViewModel
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EntryCategoryMemoryTest {
    @Test fun successfulNewEntriesPersistSeparatelyAndEditsOrFailuresDoNotChangeMemory() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val prefs = context.getSharedPreferences("home_test_entry_categories", Context.MODE_PRIVATE)
        // Isolate preferences from the application and other instrumentation tests.
        val app = object : Application() {
            override fun getSharedPreferences(name: String, mode: Int) = prefs
        }
        prefs.edit().clear().commit()
        val db = Room.inMemoryDatabaseBuilder(context, JianjiDatabase::class.java).build()
        fun vm() = TransactionViewModel(app, TransactionRepository(db.transactionDao()),
            AccountRepository(db.accountDao()), TagRepository(db.tagDao()), db)
        try {
            val food = db.categoryDao().insert(Category(name = "餐饮", type = CategoryType.EXPENSE))
            val transit = db.categoryDao().insert(Category(name = "交通", type = CategoryType.EXPENSE))
            val salary = db.categoryDao().insert(Category(name = "工资", type = CategoryType.INCOME))
            val system = db.categoryDao().insert(Category(name = CategoryRepository.TRANSFER_NAME,
                type = CategoryType.EXPENSE, isSystem = true))
            val accountA = db.accountDao().insert(Account(name = "A"))
            val accountB = db.accountDao().insert(Account(name = "B"))
            val old = Transaction(categoryId = food, amountCents = 100, type = TransactionType.EXPENSE, date = LocalDateTime.now())
            val oldId = db.transactionDao().insert(old)
            val first = vm()
            assertEquals(food, first.getRecentCategoryIds()[TransactionType.EXPENSE])
            // A backdated new entry is still the last successfully saved entry.
            first.saveTransaction(old.copy(categoryId = transit, date = old.date.minusMonths(1)))
            first.saveTransaction(old.copy(categoryId = salary, type = TransactionType.INCOME))
            assertEquals(mapOf(TransactionType.EXPENSE to transit, TransactionType.INCOME to salary), vm().getRecentCategoryIds())
            first.saveTransaction(old.copy(id = oldId, categoryId = food, amountCents = 200))
            assertEquals(transit, first.getRecentCategoryIds()[TransactionType.EXPENSE])
            val countBeforeFailure = db.transactionDao().getAllSnapshot().size
            try {
                first.saveTransaction(old.copy(categoryId = food), tagIds = listOf(Long.MAX_VALUE))
                fail("Invalid tag must roll back the complete write")
            } catch (_: android.database.sqlite.SQLiteConstraintException) { }
            assertEquals(countBeforeFailure, db.transactionDao().getAllSnapshot().size)
            assertEquals(transit, vm().getRecentCategoryIds()[TransactionType.EXPENSE])
            first.saveTransaction(old.copy(categoryId = system, type = TransactionType.TRANSFER,
                accountId = accountA, toAccountId = accountB))
            assertEquals(mapOf(TransactionType.EXPENSE to transit, TransactionType.INCOME to salary), vm().getRecentCategoryIds())
            // Verify the value is stored in SharedPreferences as well as returned by a new ViewModel.
            assertEquals(transit, context.getSharedPreferences("home_test_entry_categories", Context.MODE_PRIVATE)
                .getLong(TransactionType.EXPENSE.name, 0))
        } finally {
            db.close()
            prefs.edit().clear().commit()
        }
    }
}
