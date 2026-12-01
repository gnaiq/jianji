package com.example.jianji.ui.screens

import com.example.jianji.data.Category
import com.example.jianji.data.CategoryType
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import com.example.jianji.data.matchesAccount
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatisticsDataTest {
    @Test
    fun currentMonthStopsAtTodayAndComparesTheSameNumberOfDays() {
        val today = LocalDate.parse("2026-12-12")
        val range = StatisticsPeriod.MONTH.range(today, today)
        assertEquals(LocalDate.parse("2026-12-13"), range.end)
        assertEquals(LocalDate.parse("2026-11-13"), range.previousEnd)

        val entries = listOf(
            entry(today, 1850), entry(today, 1200),
            entry(today, 9000, TransactionType.INCOME),
            entry(today, 30000, TransactionType.TRANSFER)
        )
        val buckets = StatisticsPeriod.MONTH.buckets(range, entries, TransactionType.EXPENSE)
        assertEquals(12, buckets.size)
        assertEquals(3050L, buckets.last().cents)
        assertEquals(3050L, buckets.sumOf { it.cents })
        assertEquals(0L, buckets.first().cents)
    }

    @Test
    fun completedPeriodsAndCrossYearWeeksUseExclusiveEndDates() {
        val today = LocalDate.parse("2026-01-02")
        val week = StatisticsPeriod.WEEK.range(today, today)
        assertEquals(LocalDate.parse("2025-12-29"), week.start)
        assertEquals(LocalDate.parse("2026-01-03"), week.end)
        assertEquals(LocalDate.parse("2025-12-27"), week.previousEnd)

        val anchor = LocalDate.parse("2025-11-15")
        val month = StatisticsPeriod.MONTH.range(anchor, today)
        assertFalse(month.isCurrent)
        assertEquals(LocalDate.parse("2025-12-01"), month.end)
        assertEquals(month.start, month.previousEnd)
        assertEquals(LocalDate.parse("2025-12-01"), StatisticsPeriod.MONTH.move(month.start, 1))
    }

    @Test
    fun shorterPreviousMonthAndPartialYearAreClamped() {
        val today = LocalDate.parse("2026-03-30")
        assertEquals(LocalDate.parse("2026-03-01"), StatisticsPeriod.MONTH.range(today, today).previousEnd)
        val year = StatisticsPeriod.YEAR.range(today, today)
        val buckets = StatisticsPeriod.YEAR.buckets(year, listOf(entry(today, 300)), TransactionType.EXPENSE)
        assertEquals(3, buckets.size)
        assertEquals(LocalDate.parse("2026-03-31"), buckets.last().end)
        assertEquals(300L, buckets.last().cents)
    }

    @Test
    fun rankingAndDrilldownCountParentAndChildrenOnce() {
        val today = LocalDate.parse("2026-12-12")
        val categories = listOf(
            Category(id = 1, name = "生活", type = CategoryType.EXPENSE),
            Category(id = 2, name = "餐饮", parentId = 1, type = CategoryType.EXPENSE)
        )
        val rows = listOf(entry(today, 1850).copy(categoryId = 1), entry(today, 1200))
        assertEquals(listOf(1L to 3050L), rows.statisticsRanking(categories, TransactionType.EXPENSE, true))
        val ids = categories.statisticCategoryIds(1, true)
        assertEquals(3050L, rows.filter { it.categoryId in ids }.sumOf { it.amountCents })
        assertEquals(listOf(1L to 1850L, 2L to 1200L), rows.statisticsRanking(categories, TransactionType.EXPENSE, false))
    }

    @Test
    fun transferMatchesBothAccountsButDoesNotEnterCashFlow() {
        val transfer = entry(LocalDate.parse("2026-12-12"), 30000, TransactionType.TRANSFER)
            .copy(accountId = 1, toAccountId = 2)
        assertTrue(transfer.matchesAccount(1))
        assertTrue(transfer.matchesAccount(2))
        assertFalse(transfer.matchesAccount(3))
        assertEquals(0L, listOf(transfer).sumCentsByType(TransactionType.EXPENSE))
    }

    private fun entry(date: LocalDate, cents: Long, type: TransactionType = TransactionType.EXPENSE) =
        Transaction(categoryId = 2, amountCents = cents, type = type, date = date.atStartOfDay())
}
