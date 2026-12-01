package com.example.jianji.ui.screens

import com.example.jianji.data.Category
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal enum class StatisticsPeriod(val label: String) {
    WEEK("周"), MONTH("月"), YEAR("年");

    fun start(date: LocalDate): LocalDate = when (this) {
        WEEK -> date.minusDays(date.dayOfWeek.value.toLong() - 1)
        MONTH -> date.withDayOfMonth(1)
        YEAR -> date.withDayOfYear(1)
    }

    fun move(start: LocalDate, periods: Long): LocalDate = when (this) {
        WEEK -> start.plusWeeks(periods)
        MONTH -> start.plusMonths(periods)
        YEAR -> start.plusYears(periods)
    }
}

internal data class StatisticsRange(
    val start: LocalDate,
    val end: LocalDate,
    val periodEnd: LocalDate,
    val previousStart: LocalDate,
    val previousEnd: LocalDate,
    val isCurrent: Boolean
)

internal fun StatisticsPeriod.range(anchor: LocalDate, today: LocalDate): StatisticsRange {
    val start = start(minOf(anchor, today))
    val periodEnd = move(start, 1)
    val end = minOf(periodEnd, today.plusDays(1))
    val previous = move(start, -1)
    val isCurrent = start == this.start(today)
    val previousEnd = if (end < periodEnd) {
        minOf(start, previous.plusDays(ChronoUnit.DAYS.between(start, end)))
    } else start
    return StatisticsRange(start, end, periodEnd, previous, previousEnd, isCurrent)
}

internal data class StatisticsBucket(val start: LocalDate, val end: LocalDate, val cents: Long)

internal fun StatisticsPeriod.buckets(
    range: StatisticsRange,
    rows: List<Transaction>,
    type: TransactionType
): List<StatisticsBucket> {
    val monthly = this == StatisticsPeriod.YEAR
    val totals = rows.filter { it.type == type && it.deletedAt == null }
        .groupingBy { if (monthly) it.date.toLocalDate().withDayOfMonth(1) else it.date.toLocalDate() }
        .fold(0L) { total, row -> total + row.amountCents }
    return buildList {
        var date = range.start
        while (date < range.end) {
            val next = minOf(range.end, if (monthly) date.plusMonths(1) else date.plusDays(1))
            add(StatisticsBucket(date, next, totals[date] ?: 0L))
            date = next
        }
    }
}

internal fun List<Category>.statisticCategoryIds(categoryId: Long, includeChildren: Boolean): Set<Long> =
    buildSet {
        add(categoryId)
        if (includeChildren) this@statisticCategoryIds.forEach { if (it.parentId == categoryId) add(it.id) }
    }

internal fun List<Transaction>.statisticsRanking(
    categories: List<Category>,
    type: TransactionType,
    groupByParent: Boolean
): List<Pair<Long, Long>> {
    val parents = if (groupByParent) categories.filterNot { it.isMajor }
        .associate { it.id to it.parentId } else emptyMap()
    return filter { it.type == type && it.deletedAt == null }.groupingBy { parents[it.categoryId] ?: it.categoryId }
        .fold(0L) { total, row -> total + row.amountCents }
        .toList().sortedWith(compareByDescending<Pair<Long, Long>> { it.second }.thenBy { it.first })
}
