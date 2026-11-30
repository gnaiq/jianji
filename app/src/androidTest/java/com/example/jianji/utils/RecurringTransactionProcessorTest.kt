package com.example.jianji.utils

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.jianji.data.Category
import com.example.jianji.data.CategoryType
import com.example.jianji.data.JianjiDatabase
import com.example.jianji.data.RecurringFrequency
import com.example.jianji.data.RecurringTransaction
import com.example.jianji.data.RecurringTransactionProcessor
import com.example.jianji.data.TransactionType
import java.time.LocalDateTime
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecurringTransactionProcessorTest {
    @Test
    fun postsAllMissedOccurrencesOnceAcrossBatches() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), JianjiDatabase::class.java)
            .build()
        try {
            val first = LocalDateTime.parse("2020-01-01T00:00:00")
            val category = db.categoryDao().insert(Category(name = "周期交易", type = CategoryType.EXPENSE))
            val ruleId = db.recurringTransactionDao().insert(
                RecurringTransaction(
                    categoryId = category, amountCents = 820, type = TransactionType.EXPENSE,
                    frequency = RecurringFrequency.DAILY, nextRunDate = first
                )
            )
            val processor = RecurringTransactionProcessor(db)
            val firstRun = async { processor.processDue(first.plusDays(1004)) }
            val overlappingRun = async { processor.processDue(first.plusDays(1004)) }
            firstRun.await()
            overlappingRun.await()

            val transactions = db.transactionDao().getAllSnapshot()
            assertEquals((0L..1004L).map { first.plusDays(it) }, transactions.map { it.date }.sorted())
            assertEquals(first.plusDays(1005), db.recurringTransactionDao().getById(ruleId)?.nextRunDate)
        } finally {
            db.close()
        }
    }
}
