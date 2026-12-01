package com.example.jianji.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.example.jianji.data.*
import com.example.jianji.core.common.DateUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * 交易核心 ViewModel：交易 CRUD、回收站、当月/当日汇总。
 * 按领域拆分后，仅保留交易相关职责，单文件从 410 行降至 ~150 行。
 */
class TransactionViewModel(
    application: Application,
    private val transactionRepository: TransactionRepository,
    private val accountRepo: AccountRepository,
    private val tagRepo: TagRepository,
    private val database: JianjiDatabase
) : AndroidViewModel(application) {

    val hasTransactions = transactionRepository.observeHasTransactions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun pageHistory(filters: SearchFilters) = transactionRepository.pageHistory(filters)

    fun observeHistoryTotals(filters: SearchFilters) = transactionRepository.observeHistoryTotals(filters)

    fun observeAnnualExpenses(start: LocalDateTime, end: LocalDateTime, accountId: Long?) =
        transactionRepository.observeAnnualExpenses(start, end, accountId)

    val today = currentDayFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LocalDate.now())

    fun searchByText(text: String) = transactionRepository.searchByText(text)

    fun transactionsInRange(start: LocalDateTime, end: LocalDateTime) =
        transactionRepository.getTransactionsByDateRange(start, end)

    // 回收站
    val deletedTransactions: StateFlow<List<Transaction>> = transactionRepository.getDeletedTransactions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // 当月收支（SQL SUM + date 索引下推，月份边界自动切换）
    val monthlyIncome: StateFlow<Double> = currentMonthFlow()
        .flatMapLatest { ym ->
            transactionRepository.observeSumByType(
                TransactionType.INCOME, ym.atDay(1).atStartOfDay(), ym.plusMonths(1).atDay(1).atStartOfDay()
            )
        }
        .map { it ?: 0.0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val monthlyExpense: StateFlow<Double> = currentMonthFlow()
        .flatMapLatest { ym ->
            transactionRepository.observeSumByType(
                TransactionType.EXPENSE, ym.atDay(1).atStartOfDay(), ym.plusMonths(1).atDay(1).atStartOfDay()
            )
        }
        .map { it ?: 0.0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    // 今日支出
    val dailyExpense: StateFlow<Double> = today
        .flatMapLatest { day ->
            transactionRepository.observeSumByType(
                TransactionType.EXPENSE, day.atStartOfDay(), day.plusDays(1).atStartOfDay()
            )
        }
        .map { it ?: 0.0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    // 各账户实时余额（由交易汇总计算）
    // 修复 B3-4 + P3-1：余额改由 DAO SQL 聚合（observeAccountBalances，UNION ALL 四类型，
    // 吃 accountId 索引），仅在最终输出时除以 100，避免逐笔 Double 累加的浮点误差与 O(n) 内存扫描。
    val accountBalances: StateFlow<Map<Long, Double>> = transactionRepository.observeAccountBalances()
        .map { balances -> balances.associate { it.accountId to it.balanceCents / 100.0 } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // 高频分类：按交易笔数降序取各类型前 6 个 categoryId
    suspend fun getTopCategoryIdsByType(type: TransactionType): List<Long> =
        transactionRepository.getTopCategoryIdsByType(type)

    // -- Transaction CRUD --
    suspend fun saveTransaction(transaction: Transaction, tagIds: List<Long> = emptyList()) {
        database.withTransaction {
            val accountId = if (transaction.id == 0L && transaction.type != TransactionType.TRANSFER) {
                transaction.accountId ?: accountRepo.getDefault()?.id
            } else {
                transaction.accountId
            }
            if (transaction.type == TransactionType.TRANSFER) {
                require(accountId != null && accountRepo.getById(accountId) != null) { "转出账户已不存在" }
                require(transaction.toAccountId?.let { accountRepo.getById(it) } != null) { "转入账户已不存在" }
            }
            val tx = transaction.copy(
                accountId = accountId,
                toAccountId = transaction.toAccountId.takeIf { transaction.type == TransactionType.TRANSFER }
            )
            val id = if (tx.id == 0L) {
                transactionRepository.insertTransaction(tx)
            } else {
                val stored = requireNotNull(database.transactionDao().getById(tx.id)) { "这笔交易已不存在" }
                require(stored.deletedAt == null) { "这笔交易已移入回收站" }
                transactionRepository.updateTransaction(tx.copy(updatedAt = LocalDateTime.now()))
                tx.id
            }
            if (tx.id != 0L || tagIds.isNotEmpty()) tagRepo.setTransactionTags(id, tagIds.distinct())
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch { transactionRepository.deleteTransaction(transaction) }
    }

    // -- 回收站 --
    suspend fun softDelete(transaction: Transaction) = transactionRepository.softDelete(transaction)

    fun restoreTransaction(id: Long) {
        viewModelScope.launch { transactionRepository.restoreTransaction(id) }
    }

    fun purgeDeleted() {
        viewModelScope.launch { transactionRepository.purgeDeleted() }
    }

    fun getTransactionsByTagIds(ids: Set<Long>): Flow<List<Transaction>> =
        transactionRepository.getTransactionsByTagIds(ids.toList())

    // -- Snapshots for export --
    suspend fun getAllTransactionsSnapshot(): List<Transaction> = transactionRepository.getAllSnapshot()
    suspend fun getTransactionsByDateSnapshot(start: LocalDateTime, end: LocalDateTime): List<Transaction> =
        transactionRepository.getByDateRangeSnapshot(start, end)

    fun deleteAll() {
        viewModelScope.launch { transactionRepository.deleteAll() }
    }

    fun reassignAccountToNull(accountId: Long) {
        viewModelScope.launch { transactionRepository.reassignAccountToNull(accountId) }
    }

    // -- 时间边界 Flow --
    private fun currentMonthFlow(): Flow<YearMonth> = flow {
        while (true) {
            val (start, end) = DateUtils.currentMonthRange()
            emit(YearMonth.from(start.toLocalDate()))
            val waitMs = Duration.between(LocalDateTime.now(), end).toMillis()
            delay(if (waitMs > 0) waitMs else 1000L)
        }
    }

    private fun currentDayFlow(): Flow<LocalDate> = flow {
        while (true) {
            val (start, end) = DateUtils.todayRange()
            emit(start.toLocalDate())
            val waitMs = Duration.between(LocalDateTime.now(), end).toMillis()
            delay(if (waitMs > 0) waitMs else 1000L)
        }
    }
}

/**
 * 修复 B3-4：账户余额以 Long 分累加（纯函数，便于单测）。
 * 输入交易列表，返回 accountId -> 余额（单位：分）。转账的起账户减、止账户加。
 */
internal fun computeAccountBalancesCents(txs: List<Transaction>): Map<Long, Long> {
    val cents = mutableMapOf<Long, Long>()
    fun add(accId: Long?, deltaCents: Long) {
        if (accId == null) return
        cents[accId] = (cents[accId] ?: 0L) + deltaCents
    }
    for (t in txs) {
        when (t.type) {
            TransactionType.INCOME -> add(t.accountId, t.amountCents)
            TransactionType.EXPENSE -> add(t.accountId, -t.amountCents)
            TransactionType.TRANSFER -> {
                add(t.accountId, -t.amountCents)
                add(t.toAccountId, t.amountCents)
            }
        }
    }
    return cents
}