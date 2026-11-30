package com.example.jianji.ui.screens

import java.math.BigDecimal

internal enum class MonthlyBudgetStatus { UNSET, NORMAL, NEAR_LIMIT, FULL, OVER }

internal data class MonthlyBudgetUsage(val status: MonthlyBudgetStatus, val progress: Float)

private val warningRatio = BigDecimal("0.8")

internal fun monthlyBudgetUsage(expense: Double, budget: Double): MonthlyBudgetUsage {
    if (budget <= 0.0) return MonthlyBudgetUsage(MonthlyBudgetStatus.UNSET, 0f)
    val ratio = expense / budget
    val status = when {
        expense > budget -> MonthlyBudgetStatus.OVER
        expense == budget -> MonthlyBudgetStatus.FULL
        BigDecimal.valueOf(expense) >= BigDecimal.valueOf(budget).multiply(warningRatio) ->
            MonthlyBudgetStatus.NEAR_LIMIT
        else -> MonthlyBudgetStatus.NORMAL
    }
    return MonthlyBudgetUsage(status, ratio.coerceIn(0.0, 1.0).toFloat())
}
