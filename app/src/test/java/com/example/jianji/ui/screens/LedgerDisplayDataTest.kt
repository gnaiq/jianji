package com.example.jianji.ui.screens

import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class LedgerDisplayDataTest {
    @Test
    fun chartAxisUsesReadableTicksAndReservesPeakHeadroom() {
        val axis = StatisticsAxis.forPeak(128000L)
        assertEquals(listOf(150000L, 100000L, 50000L, 0L), axis.ticks)
        assertEquals(1280f / 1500f, axis.proportion(128000L), .001f)
        assertTrue(StatisticsAxis.forPeak(15_000_000L).maximum > 15_000_000L)
        val tiny = StatisticsAxis.forPeak(1L)
        assertTrue(tiny.maximum >= 3L)
        assertEquals(0f, tiny.proportion(0), 0f)
    }

    @Test
    fun calendarTotalsUseOnlyActiveExpensesAndUpdateExactlyInCents() {
        val day = LocalDate.parse("2026-12-12")
        fun row(amount: Long, type: TransactionType = TransactionType.EXPENSE) =
            Transaction(categoryId = 1, amountCents = amount, type = type, date = day.atTime(8, 0))
        val sample = listOf(
            row(1850), row(1200), row(10000, TransactionType.INCOME), row(30000, TransactionType.TRANSFER),
            row(900).copy(deletedAt = day.atTime(10, 0)), row(1100).copy(date = day.minusDays(1).atStartOfDay())
        )
        assertEquals(3050L, sample.calendarExpenseTotals()[day])
        assertEquals(3550L, (sample + row(500)).calendarExpenseTotals()[day])
        assertEquals(1100L, sample.calendarExpenseTotals()[day.minusDays(1)])
    }
}
