package com.example.jianji.core.common

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

internal data class AnnualPosterContent(val stats: AnnualPosterStats, val hideAmounts: Boolean) {
    val title get() = "${stats.year} 年度账单"
    val period get() = if (stats.yearToDate) "截至 ${stats.through}" else "1 月 1 日至 12 月 31 日"
    val count get() = "${stats.transactionCount} 笔收支"
    val dayCount get() = "按 ${stats.calendarDays} 个自然日计算"
    val footer get() = if (hideAmounts) "金额已隐藏 · 收支不含账户间转账" else "收支不含账户间转账"
    val fileName get() = "简记-${stats.year}年度账单${if (hideAmounts) "-隐藏金额" else ""}.png"

    fun amount(cents: Long): String = if (hideAmounts) "••••" else formatAmount(cents)
    fun peakMonth(): String {
        val (month, cents) = stats.peakMonth ?: return "本期暂无支出"
        return "峰值 $month 月" + if (hideAmounts) "" else " · ${amount(cents)}"
    }

    fun peakDay(): String = stats.peakDay?.first?.let { "${it.monthValue} 月 ${it.dayOfMonth} 日" }
        ?: "暂无支出"

    fun shareOfExpense(cents: Long): String =
        BigDecimal.valueOf(cents).movePointRight(2)
            .divide(BigDecimal.valueOf(stats.expenseCents), 1, RoundingMode.HALF_UP)
            .stripTrailingZeros().toPlainString() + "%"

    fun description(): String = buildList {
        add(title)
        add(period)
        add("全部账户")
        add(count)
        if (!hideAmounts) {
            add("总支出 ${amount(stats.expenseCents)}")
            add("收入 ${amount(stats.incomeCents)}")
            add("净收支 ${amount(stats.netCents)}")
        }
        if (stats.expenseCents > 0) {
            stats.categories.forEach { category ->
                add("${category.name} 占总支出 ${shareOfExpense(category.cents)}" +
                    if (hideAmounts) "" else " ${amount(category.cents)}")
            }
            add(peakMonth())
            val peakAmount = stats.peakDay?.second
            if (peakAmount != null) {
                add("最高单日 ${peakDay()}" + if (hideAmounts) "" else " ${amount(peakAmount)}")
            }
        } else {
            add("本期暂无支出")
        }
        if (!hideAmounts) add("日均支出 ${amount(stats.averageDailyExpenseCents)}")
        add(dayCount)
        add(footer)
    }.joinToString("，")

    private fun formatAmount(cents: Long): String {
        val format = NumberFormat.getNumberInstance(Locale.CHINA).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val yuan = BigDecimal.valueOf(cents, 2)
        return (if (cents < 0) "−" else "") + "¥" + format.format(yuan.abs())
    }
}
