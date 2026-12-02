package com.example.jianji.core.common

import com.example.jianji.data.Category
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal data class AnnualPosterStats(
    val year: Int,
    val through: LocalDate,
    val yearToDate: Boolean,
    val calendarDays: Int,
    val incomeCents: Long,
    val expenseCents: Long,
    val transactionCount: Int,
    val categories: List<AnnualSpendingCategory>,
    val monthlyExpense: List<Long?>,
    val peakMonth: Pair<Int, Long>?,
    val peakDay: Pair<LocalDate, Long>?,
    val averageDailyExpenseCents: Long
) {
    val netCents get() = incomeCents - expenseCents
}

internal data class AnnualSpendingCategory(val name: String, val cents: Long)

internal object AnnualPosterCalculator {
    fun years(transactions: List<Transaction>, today: LocalDate): List<Int> =
        transactions.asSequence()
            .filter { it.isRecordedBy(today) }
            .map { it.date.year }
            .plus(today.year)
            .distinct()
            .sortedDescending()
            .toList()

    fun calculate(
        transactions: List<Transaction>,
        categories: List<Category>,
        year: Int,
        today: LocalDate
    ): AnnualPosterStats {
        require(year <= today.year)
        val first = LocalDate.of(year, 1, 1)
        val through = minOf(today, LocalDate.of(year, 12, 31))
        val days = ChronoUnit.DAYS.between(first, through).toInt() + 1
        val months = LongArray(through.monthValue)
        val daily = mutableMapOf<LocalDate, Long>()
        val byCategory = mutableMapOf<Long, Long>()
        var income = 0L
        var expense = 0L
        var count = 0
        for (transaction in transactions) {
            if (transaction.date.year != year || !transaction.isRecordedBy(through)) continue
            count++
            if (transaction.type == TransactionType.INCOME) {
                income += transaction.amountCents
            } else {
                val date = transaction.date.toLocalDate()
                val cents = transaction.amountCents
                expense += cents
                months[date.monthValue - 1] += cents
                daily.merge(date, cents, Long::plus)
                byCategory.merge(transaction.categoryId, cents, Long::plus)
            }
        }

        val names = categories.associate { it.id to it.name }
        val ranked = byCategory.entries.sortedWith(
            compareByDescending<Map.Entry<Long, Long>> { it.value }.thenBy { it.key }
        )
        val visibleCategories = ranked.take(3).map { (id, cents) ->
            AnnualSpendingCategory(names[id]?.takeIf(String::isNotBlank) ?: "未分类", cents)
        }.toMutableList()
        val remaining = ranked.drop(3)
        if (remaining.isNotEmpty()) {
            visibleCategories += AnnualSpendingCategory("其余 ${remaining.size} 类", remaining.sumOf { it.value })
        }

        val peakMonth = months.indices.maxBy { months[it] }
            .takeIf { months[it] > 0 }?.let { (it + 1) to months[it] }
        val peakDay = daily.entries.minWithOrNull(
            compareByDescending<Map.Entry<LocalDate, Long>> { it.value }.thenBy { it.key }
        )?.takeIf { it.value > 0 }?.toPair()

        return AnnualPosterStats(
            year = year,
            through = through,
            yearToDate = year == today.year,
            calendarDays = days,
            incomeCents = income,
            expenseCents = expense,
            transactionCount = count,
            categories = visibleCategories,
            monthlyExpense = List(12) { months.getOrNull(it) },
            peakMonth = peakMonth,
            peakDay = peakDay,
            averageDailyExpenseCents = expense / days + if (expense % days * 2 >= days) 1 else 0
        )
    }

    private fun Transaction.isRecordedBy(through: LocalDate): Boolean =
        deletedAt == null && type != TransactionType.TRANSFER && date.toLocalDate() <= through
}
