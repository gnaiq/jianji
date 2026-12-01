package com.example.jianji.ui.screens

import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyExpenseTest {
    @Test
    fun addsOnlyActiveExpensesInCents() {
        val expense = transaction(TransactionType.EXPENSE, 1850)
        val secondExpense = transaction(TransactionType.EXPENSE, 1200)
        val otherTransactions = listOf(
            transaction(TransactionType.INCOME, 10000),
            transaction(TransactionType.TRANSFER, 30000),
            transaction(TransactionType.EXPENSE, 900).copy(deletedAt = expense.date)
        )
        val transactions = listOf(expense, secondExpense) + otherTransactions
        assertEquals(3050L, transactions.sumCentsByType(TransactionType.EXPENSE))
        assertEquals(1200L, (transactions - expense).sumCentsByType(TransactionType.EXPENSE))
        assertEquals(0L, otherTransactions.sumCentsByType(TransactionType.EXPENSE))
    }

    private fun transaction(type: TransactionType, cents: Long) = Transaction(
        categoryId = 1L,
        amountCents = cents,
        type = type,
        date = LocalDateTime.of(2026, 12, 1, 9, 0)
    )
}
