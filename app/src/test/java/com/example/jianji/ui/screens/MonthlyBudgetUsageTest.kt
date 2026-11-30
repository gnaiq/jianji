package com.example.jianji.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class MonthlyBudgetUsageTest {
    @Test
    fun statusUsesUnclampedRatioAtEveryBoundary() {
        assertEquals(MonthlyBudgetStatus.UNSET, monthlyBudgetUsage(101.0, 0.0).status)
        assertEquals(MonthlyBudgetStatus.NORMAL, monthlyBudgetUsage(79.99, 100.0).status)
        assertEquals(MonthlyBudgetStatus.NEAR_LIMIT, monthlyBudgetUsage(80.0, 100.0).status)
        assertEquals(MonthlyBudgetStatus.NEAR_LIMIT, monthlyBudgetUsage(0.44, 0.55).status)
        assertEquals(MonthlyBudgetStatus.FULL, monthlyBudgetUsage(100.0, 100.0).status)
        assertEquals(MonthlyBudgetStatus.OVER, monthlyBudgetUsage(100.01, 100.0).status)
        assertEquals(1f, monthlyBudgetUsage(101.0, 100.0).progress, 0f)
    }
}
