package com.example.jianji.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import kotlinx.coroutines.flow.Flow
import com.example.jianji.core.common.MoneyExpression
import java.time.LocalDateTime
import java.time.YearMonth
import com.example.jianji.data.*
import com.example.jianji.data.*

class TransactionRepository(private val transactionDao: TransactionDao) {
    fun getAllTransactions(): Flow<List<Transaction>> = transactionDao.getAllTransactions()

    fun observeHasTransactions(): Flow<Boolean> = transactionDao.observeHasTransactions()

    fun pageHistory(filters: SearchFilters) =
        Pager(PagingConfig(pageSize = 50, maxSize = 300)) { transactionDao.pageHistory(filters.toHistoryQuery()) }.flow

    fun observeHistoryTotals(filters: SearchFilters) = transactionDao.observeHistoryTotals(filters.toHistoryQuery(totals = true))

    fun observeAnnualExpenses(start: LocalDateTime, end: LocalDateTime, accountId: Long?) =
        transactionDao.observeAnnualExpenses(start, end, accountId)

    fun searchByText(text: String): Flow<List<Transaction>> = transactionDao.searchByText(text.toSearchPattern())

    fun getTransactionsByDateRange(startDate: LocalDateTime, endDate: LocalDateTime): Flow<List<Transaction>> =
        transactionDao.getTransactionsByDateRange(startDate, endDate)

    fun getTransactionsByCategory(categoryId: Long): Flow<List<Transaction>> =
        transactionDao.getTransactionsByCategory(categoryId)

    fun getTransactionsByType(type: TransactionType): Flow<List<Transaction>> =
        transactionDao.getTransactionsByType(type)

    fun getByAccount(accountId: Long): Flow<List<Transaction>> =
        transactionDao.getByAccount(accountId)

    suspend fun insertTransaction(transaction: Transaction): Long {
        transaction.requireValidTransaction()
        return transactionDao.insert(transaction)
    }

    suspend fun insertAll(transactions: List<Transaction>): List<Long> {
        transactions.forEach { it.requireValidTransaction() }
        return transactionDao.insertAll(transactions)
    }

    suspend fun updateTransaction(transaction: Transaction) {
        transaction.requireValidTransaction()
        transactionDao.update(transaction)
    }

    suspend fun deleteTransaction(transaction: Transaction) =
        transactionDao.delete(transaction)

    // 软删（回收站，§5）：标记 deleted_at，不物理删除
    suspend fun softDelete(transaction: Transaction) =
        transactionDao.softDeleteById(transaction.id, LocalDateTime.now())

    fun getDeletedTransactions(): Flow<List<Transaction>> =
        transactionDao.getDeletedTransactions()

    suspend fun restoreTransaction(id: Long) = transactionDao.restoreTransaction(id)

    suspend fun purgeConfirmedDeleted(ids: List<Long>) = transactionDao.purgeConfirmedDeleted(ids)

    fun getTransactionsByTagIds(tagIds: List<Long>): Flow<List<Transaction>> =
        transactionDao.getTransactionsByTagIds(tagIds)

    suspend fun getSumByType(type: TransactionType, startDate: LocalDateTime, endDate: LocalDateTime): Double =
        transactionDao.getSumByType(type, startDate, endDate) ?: 0.0

    fun observeSumByType(type: TransactionType, startDate: LocalDateTime, endDate: LocalDateTime): Flow<Double?> =
        transactionDao.observeSumByType(type, startDate, endDate)

    // P3-1 余额 SQL 聚合（UNION ALL 四类型，吃 accountId 索引）
    fun observeAccountBalances(): Flow<List<AccountBalance>> =
        transactionDao.observeAccountBalances()

    suspend fun getSumByCategoryAndType(categoryId: Long, type: TransactionType, startDate: LocalDateTime, endDate: LocalDateTime): Double =
        transactionDao.getSumByCategoryAndType(categoryId, type, startDate, endDate) ?: 0.0

    suspend fun deleteAll() = transactionDao.deleteAll()

    // 删除账户前，将该账户下的交易 accountId 置空（解绑），避免悬空引用
    suspend fun reassignAccountToNull(accountId: Long) {
        transactionDao.clearAccount(accountId)
        transactionDao.clearToAccount(accountId)
    }

    // 高频分类：按交易笔数降序取各类型 top categoryId
    suspend fun getTopCategoryIdsByType(type: TransactionType): List<Long> =
        transactionDao.getTopCategoryUsagesByType(type).map { it.categoryId }

    suspend fun getCount(): Int = transactionDao.getCount()

    suspend fun getByDateRangeSnapshot(startDate: LocalDateTime, endDate: LocalDateTime): List<Transaction> =
        transactionDao.getByDateRangeSnapshot(startDate, endDate)

    suspend fun getAllSnapshot(): List<Transaction> = transactionDao.getAllSnapshot()

    // 预算进度计算
    suspend fun getBudgetProgress(
        year: Int,
        month: Int,
        budget: Budget?,
        categoryId: Long? = null
    ): BudgetProgress {
        if (budget == null) return BudgetProgress(0.0, 0.0, 0.0)
        val ym = YearMonth.of(year, month)
        val start = ym.atDay(1).atStartOfDay()
        val end = ym.plusMonths(1).atDay(1).atStartOfDay()
        val spent = if (categoryId != null) {
            transactionDao.getSumByCategoryAndType(categoryId, TransactionType.EXPENSE, start, end) ?: 0.0
        } else {
            transactionDao.getSumByType(TransactionType.EXPENSE, start, end) ?: 0.0
        }
        val budgetCents = budget.amountCents / 100.0
        return BudgetProgress(spent, budgetCents, if (budgetCents > 0) spent / budgetCents else 0.0)
    }
}

data class BudgetProgress(
    val spent: Double,
    val budget: Double,
    val ratio: Double // 0.0 ~ 1.0+, 超过 1.0 表示超支
)


internal fun Transaction.requireValidTransaction(enforceAmountLimit: Boolean = true) {
    require(amountCents > 0 && (!enforceAmountLimit || amountCents <= MoneyExpression.MAX_CENTS)) {
        "金额超出可记账范围"
    }
    if (type == TransactionType.TRANSFER) {
        require(accountId != null && toAccountId != null && accountId != toAccountId) {
            "转账需要两个不同的账户"
        }
    }
}
