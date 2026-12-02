package com.example.jianji.core.common

import com.example.jianji.data.Category
import com.example.jianji.data.CategoryType
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class AnnualPosterCalculatorTest {
    private val today = LocalDate.of(2026, 8, 18)

    @Test
    fun selectsOnlyRecordedYearsAndIncludesTodayThroughMidnight() {
        val rows = listOf(
            row("2024-05-03", 500, type = TransactionType.TRANSFER),
            row("2023-01-03", 800).let { it.copy(deletedAt = it.date) },
            row("2025-12-31", 200),
            row("2026-08-18", 12),
            row("2026-08-19", 300),
            row("2027-01-01", 400)
        )
        assertEquals(listOf(2026, 2025), AnnualPosterCalculator.years(rows, today))
        assertEquals(listOf(2026), AnnualPosterCalculator.years(emptyList(), today))
        val stats = AnnualPosterCalculator.calculate(rows, emptyList(), 2026, today)
        assertEquals(today, stats.through)
        assertEquals(230, stats.calendarDays)
        assertEquals(1, stats.transactionCount)
        assertEquals(12L, stats.expenseCents)
        assertEquals(-12L, stats.netCents)
        assertEquals(listOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 12L, null, null, null, null), stats.monthlyExpense)
    }

    @Test
    fun reconcilesCategoriesPeaksAndRoundingUsingCents() {
        val rows = listOf(
            row("2024-02-01", 13_000, category = 2),
            row("2024-02-01", 5_000, category = 1),
            row("2024-02-02", 3_000, category = 3),
            row("2024-03-01", 8_000, category = 2),
            row("2024-03-01", 10_000, category = 1),
            row("2024-03-02", 2_000, category = 4),
            row("2024-03-02", 1_000, category = 5),
            row("2024-12-31", 210, type = TransactionType.INCOME)
        )
        val categories = (1L..2L).map { Category(id = it, name = "分类 $it", type = CategoryType.EXPENSE) }
        val stats = AnnualPosterCalculator.calculate(rows.reversed(), categories, 2024, today)
        assertEquals(366, stats.calendarDays)
        assertEquals(LocalDate.of(2024, 12, 31), stats.through)
        assertEquals(210L, stats.incomeCents)
        assertEquals(42_000L, stats.expenseCents)
        assertEquals(-41_790L, stats.netCents)
        assertEquals(8, stats.transactionCount)
        assertEquals(115L, stats.averageDailyExpenseCents)
        assertEquals(2 to 21_000L, stats.peakMonth)
        assertEquals(LocalDate.of(2024, 2, 1) to 18_000L, stats.peakDay)
        assertEquals(listOf("分类 2", "分类 1", "未分类", "其余 2 类"), stats.categories.map { it.name })
        assertEquals(listOf(21_000L, 15_000L, 3_000L, 3_000L), stats.categories.map { it.cents })
        assertEquals(stats.expenseCents, stats.categories.sumOf { it.cents })
    }

    @Test
    fun exposesNoSpendingPeaksForIncomeOnlyOrEmptyYears() {
        val rows = listOf(row("2026-01-01", 500, type = TransactionType.INCOME))
        val stats = AnnualPosterCalculator.calculate(rows, emptyList(), 2026, today)
        assertEquals(1, stats.transactionCount)
        assertEquals(500L, stats.netCents)
        assertEquals(0L, stats.averageDailyExpenseCents)
        assertNull(stats.peakDay)
        assertNull(stats.peakMonth)
        assertEquals(0, AnnualPosterCalculator.calculate(rows, emptyList(), 2025, today).transactionCount)
    }

    private fun row(
        day: String,
        cents: Long,
        category: Long = 1,
        type: TransactionType = TransactionType.EXPENSE
    ) = Transaction(categoryId = category, amountCents = cents, type = type, date = LocalDate.parse(day).atTime(23, 59))
}
