package com.example.jianji.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jianji.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.YearMonth

/**
 * 预算管理 ViewModel：预算设置、删除、进度查询。
 */
class BudgetViewModel(
    private val budgetRepo: BudgetRepository,
    private val transactionRepository: TransactionRepository
) : ViewModel() {

    fun getMonthlyBudget(yearMonth: YearMonth): Flow<Double> =
        budgetRepo.observeTotalBudget(yearMonth.year, yearMonth.monthValue)
            .map { it?.amountCents?.toDouble()?.div(100.0) ?: 0.0 }

    suspend fun getBudget(categoryId: Long?, year: Int, month: Int, period: BudgetPeriod): Budget? =
        budgetRepo.getBudget(categoryId, year, month, period)

    suspend fun setBudget(budget: Budget) {
        budgetRepo.setBudget(budget)
    }

    suspend fun deleteBudget(budget: Budget) {
        budgetRepo.delete(budget)
    }

    suspend fun getBudgetProgress(budget: Budget): BudgetProgress =
        transactionRepository.getBudgetProgress(budget)

    fun deleteAll() {
        viewModelScope.launch { budgetRepo.deleteAll() }
    }
}